/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import io.mockk.verifyOrder
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.ServiceUnavailableException
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.Response
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.model.createZaakEigenschap
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.test.org.flowable.task.api.createTestTask
import nl.info.zac.admin.ZaaktypeConfigurationBeheerService
import nl.info.zac.document.detacheddocument.DetachedDocumentService
import nl.info.zac.document.inboxdocument.InboxDocumentService
import nl.info.zac.document.inboxdocument.repository.model.InboxDocument
import nl.info.zac.event.EventingService
import nl.info.zac.flowable.ZaakProcessService
import nl.info.zac.log.LogCapture
import nl.info.zac.notification.handler.BesluittypeAndInformatieobjecttypeChangeEventHandler
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.notification.handler.DetachedDocumentChangeEventHandler
import nl.info.zac.notification.handler.FlowableProcessDataChangeEventHandler
import nl.info.zac.notification.handler.InboxDocumentChangeEventHandler
import nl.info.zac.notification.handler.IndexingChangeEventHandler
import nl.info.zac.notification.handler.ProductaanvraagChangeEventHandler
import nl.info.zac.notification.handler.ScreenEventChangeEventHandler
import nl.info.zac.notification.handler.SignaleringenChangeEventHandler
import nl.info.zac.notification.handler.ZaaktypeChangeEventHandler
import nl.info.zac.notification.inbox.HandlerStatus
import nl.info.zac.notification.inbox.InMemoryReceivedNotificationRepository
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotificationStatus
import nl.info.zac.notification.intake.createCloudEventReader
import nl.info.zac.productaanvraag.ProductaanvraagService
import nl.info.zac.search.IndexingService
import nl.info.zac.signalering.SignaleringService
import nl.info.zac.signalering.model.SignaleringSubject
import nl.info.zac.signalering.model.SignaleringVerzondenZoekParameters
import nl.info.zac.signalering.model.SignaleringZoekParameters
import nl.info.zac.task.TaskService
import nl.info.zac.websocket.event.FixedScreenEventResourceId
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import java.net.URI
import java.util.UUID

const val SECRET = "fakeSecret"

@Suppress("LargeClass")
class NotificationReceiverTest : BehaviorSpec({
    val eventingService = mockk<EventingService>()
    val productaanvraagService = mockk<ProductaanvraagService>()
    val indexingService = mockk<IndexingService>()
    val inboxDocumentService = mockk<InboxDocumentService>()
    val detachedDocumentService = mockk<DetachedDocumentService>()
    val signaleringService = mockk<SignaleringService>()
    val zaaktypeConfigurationBeheerService = mockk<ZaaktypeConfigurationBeheerService>()
    val ztcClientService = mockk<ZtcClientService>()
    val zaakProcessService = mockk<ZaakProcessService>()
    val taskService = mockk<TaskService>()
    val zrcClientService = mockk<ZrcClientService>()
    val httpHeaders = mockk<HttpHeaders>()
    val notificationEchoCorrelation = mockk<NotificationEchoCorrelation>(relaxed = true)
    val brcClientService = mockk<BrcClientService>()
    val changeEventHandlers = ChangeEventHandlers(
        signaleringenChangeEventHandler = SignaleringenChangeEventHandler(signaleringService, taskService, eventingService),
        productaanvraagChangeEventHandler = ProductaanvraagChangeEventHandler(productaanvraagService),
        indexingChangeEventHandler = IndexingChangeEventHandler(indexingService, taskService, zrcClientService),
        inboxDocumentChangeEventHandler = InboxDocumentChangeEventHandler(inboxDocumentService),
        detachedDocumentChangeEventHandler = DetachedDocumentChangeEventHandler(detachedDocumentService),
        flowableProcessDataChangeEventHandler = FlowableProcessDataChangeEventHandler(zaakProcessService),
        zaaktypeChangeEventHandler = ZaaktypeChangeEventHandler(zaaktypeConfigurationBeheerService, eventingService),
        besluittypeAndInformatieobjecttypeChangeEventHandler =
        BesluittypeAndInformatieobjecttypeChangeEventHandler(ztcClientService, eventingService),
        screenEventChangeEventHandler =
        ScreenEventChangeEventHandler(eventingService, notificationEchoCorrelation, brcClientService)
    )
    val receivedNotificationRepository = InMemoryReceivedNotificationRepository()
    val notificationProcessor = NotificationProcessor(
        receivedNotificationRepository = receivedNotificationRepository,
        changeEventHandlers = changeEventHandlers,
        signaleringMailVerzondenRepository = mockk(),
        maxAttempts = 10,
        failedRetentionDays = 14
    )
    val notificationReceiver = NotificationReceiver(
        changeEventHandlers = changeEventHandlers,
        receivedNotificationRepository = receivedNotificationRepository,
        notificationProcessor = notificationProcessor,
        cloudEventReader = createCloudEventReader(),
        secret = SECRET
    )

    /**
     * Receives the notification and then handles what is due, as the worker does right after it is woken up.
     */
    fun receive(headers: HttpHeaders, notification: Notification) =
        notificationReceiver.notificatieReceive(headers, notification).also { notificationProcessor.processDue() }

    fun receive(headers: HttpHeaders, body: String): Response {
        every { headers.getHeaderString(HttpHeaders.CONTENT_TYPE) } returns "application/json"
        every { headers.getHeaderString("ce-specversion") } returns null
        return notificationReceiver.notificatieReceive(headers, body).also { notificationProcessor.processDue() }
    }

    afterEach {
        checkUnnecessaryStub()
    }

    given(
        """
            a request containing a authorization header and
            a productaanvraag notificatie with a object type UUID for the productaanvraag object type
            """
    ) {
        val productaanvraagObjectUUID = UUID.randomUUID()
        val productTypeUUID = UUID.randomUUID()
        val notificatie = createNotificatie(
            resourceUrl = URI("https://example.com/fakeproductaanvraag/$productaanvraagObjectUUID"),
            properties = mutableMapOf("objectType" to "https://example.com/fakeproducttype/$productTypeUUID")
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { productaanvraagService.handleProductaanvraag(productaanvraagObjectUUID) } just runs

        `when`("notificatieReceive is called") {
            val response = receive(httpHeaders, notificatie)

            then(
                "the 'functional user' is added to the HTTP sessionm the productaanvraag service is invoked " +
                    "and a 'no content' response is returned"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    productaanvraagService.handleProductaanvraag(productaanvraagObjectUUID)
                }
            }
        }
    }

    given(
        "a request containing a authorization header and a zaaktype create notificatie"
    ) {
        val zaaktypeUUID = UUID.randomUUID()
        val zaaktypeUri = URI("https://example.com/fakezaaktype/$zaaktypeUUID")
        val notificatie = createNotificatie(
            resource = Resource.ZAAKTYPE,
            resourceUrl = zaaktypeUri
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUri) } just runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the zaaktype create notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                """the zaaktype configuration is updated, after that the ZAAKTYPE_CONFIGURATIES screen event is sent,
                and a 'no content' response is returned"""
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verifyOrder {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUri)
                    eventingService.send(ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated("zaaktype-configuraties"))
                }
            }
        }
    }

    given("a request containing a authorization header and a zaaktype destroy notificatie") {
        val notificatie = createNotificatie(
            resource = Resource.ZAAKTYPE,
            resourceUrl = URI("https://example.com/fakezaaktype/${UUID.randomUUID()}"),
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

        `when`("notificatieReceive is called with the zaaktype destroy notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                "no zaaktype configuration is updated, no screen event is sent and a 'no content' response is returned"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 0) {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(any())
                    eventingService.send(any<ScreenEvent>())
                }
            }
        }
    }

    given(
        "a request containing a authorization header and a zaaktype update notificatie for a zaaktype that cannot be read"
    ) {
        val zaaktypeUri = URI("https://example.com/fakezaaktype/${UUID.randomUUID()}")
        val notificatie = createNotificatie(
            resource = Resource.ZAAKTYPE,
            resourceUrl = zaaktypeUri,
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every {
            zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUri)
        } throws ServiceUnavailableException("fakeOpenZaakUnavailable")

        `when`("notificatieReceive is called with the zaaktype update notificatie") {
            val response = receive(httpHeaders, notificatie)

            then("no screen event is sent and a 'no content' response is returned") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 0) {
                    eventingService.send(any<ScreenEvent>())
                }
            }
        }
    }

    given("a request containing a authorization header and a besluittype update notificatie") {
        val notificatie = createNotificatie(
            channel = Channel.BESLUITTYPEN,
            resource = Resource.BESLUITTYPE,
            resourceUrl = URI("https://example.com/fakebesluittype/${UUID.randomUUID()}"),
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { ztcClientService.invalidateBesluittype(notificatie.resourceUrl, isDeleted = false) } just runs
        every { eventingService.send(any<ScreenEvent>()) } just runs

        `when`("notificatieReceive is called with the besluittype update notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                """only that besluittype is removed from the ZTC caches, so that a changed einde geldigheid is not
                kept in the cache, the screens that show zaaktype configuration read it again, and a 'no content'
                response is returned"""
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    ztcClientService.invalidateBesluittype(notificatie.resourceUrl, isDeleted = false)
                    eventingService.send(any<ScreenEvent>())
                    eventingService.send(ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated(FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES))
                }
            }
        }
    }

    given("a besluittype update notificatie with a kenmerk that holds a name") {
        val notificatie = createNotificatie(
            channel = Channel.BESLUITTYPEN,
            resource = Resource.BESLUITTYPE,
            resourceUrl = URI("https://example.com/fakebesluittype/${UUID.randomUUID()}"),
            action = Action.UPDATE,
            properties = mutableMapOf("naam" to "Jan Jansen")
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { ztcClientService.invalidateBesluittype(notificatie.resourceUrl, isDeleted = false) } just runs
        every { eventingService.send(any<ScreenEvent>()) } just runs

        `when`("notificatieReceive is called with the notificatie") {
            val records = LogCapture(NotificationReceiver::class).use { logCapture ->
                receive(httpHeaders, notificatie)
                logCapture.records
            }

            then("the notificatie is logged with its channel, resource URL and action, and without its kenmerken") {
                with(records.first { it.message == "Received notification" }) {
                    fields["channel"] shouldBe "BESLUITTYPEN"
                    fields["resourceUrl"] shouldBe notificatie.resourceUrl.toString()
                    fields["action"] shouldBe "UPDATE"
                    containsAnywhere("naam") shouldBe false
                    containsAnywhere("Jan Jansen") shouldBe false
                }
            }
        }
    }

    given("a request containing a authorization header and an informatieobjecttype delete notificatie") {
        val notificatie = createNotificatie(
            channel = Channel.INFORMATIEOBJECTTYPEN,
            resource = Resource.INFORMATIEOBJECTTYPE,
            resourceUrl = URI("https://example.com/fakeinformatieobjecttype/${UUID.randomUUID()}"),
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { ztcClientService.invalidateInformatieobjecttype(notificatie.resourceUrl) } just runs
        every { eventingService.send(any<ScreenEvent>()) } just runs

        `when`("notificatieReceive is called with the informatieobjecttype delete notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                """only that informatieobjecttype is removed from the ZTC caches, so that the deleted
                informatieobjecttype is not kept in the cache, the screens that show zaaktype configuration read it
                again, and a 'no content' response is returned"""
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) { ztcClientService.invalidateInformatieobjecttype(notificatie.resourceUrl) }
                verify(exactly = 1) {
                    eventingService.send(
                        ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated(FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES)
                    )
                }
            }
        }
    }

    given(
        "a request containing a authorization header and a zaaktype update notificatie"
    ) {
        val zaaktypeUUID = UUID.randomUUID()
        val zaaktypeUri = URI("https://example.com/fakezaaktype/$zaaktypeUUID")
        val notificatie = createNotificatie(
            resource = Resource.ZAAKTYPE,
            resourceUrl = zaaktypeUri,
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUri) } just runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the zaaktype update notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                """the zaaktype configuration is updated, after that the ZAAKTYPE_CONFIGURATIES screen event is sent,
                and a 'no content' response is returned"""
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verifyOrder {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUri)
                    eventingService.send(ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated("zaaktype-configuraties"))
                }
            }
        }
    }
    given(
        "A request without a authorization header and a zaaktype update notificatie"
    ) {
        val zaaktypeUUID = UUID.randomUUID()
        val zaaktypeUri = URI("https://example.com/fakezaaktype/$zaaktypeUUID")
        val notificatie = createNotificatie(
            resource = Resource.ZAAKTYPE,
            resourceUrl = zaaktypeUri,
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns null

        `when`("notificatieReceive is called with the zaaktype update notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                "a 'forbidden' response is returned"
            ) {
                response.status shouldBe Response.Status.FORBIDDEN.statusCode
                verify(exactly = 0) {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUri)
                }
            }
        }
    }
    given(
        """
            A CMMN case with a related task and a request containing an authorization header
             and a 'zaak destroy' notificatie
        """.trimIndent()
    ) {
        val zaakUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/fakezaak/$zaakUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            resourceUrl = zaakUri,
            action = Action.DELETE
        )
        val taskId = "fakeTaskId"
        val tasks = listOf(createTestTask(id = taskId))
        val signaleringZoekParametersSlot = mutableListOf<SignaleringZoekParameters>()
        val signaleringVerzondenZoekParameters = mutableListOf<SignaleringVerzondenZoekParameters>()
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { zaakProcessService.deleteInAllEngines(zaakUUID) } just Runs
        every { indexingService.removeZaak(zaakUUID) } just Runs
        every { indexingService.removeTaak(taskId) } just Runs
        every { signaleringService.deleteSignaleringen(capture(signaleringZoekParametersSlot)) } returns 2
        every { signaleringService.deleteSignaleringVerzonden(capture(signaleringVerzondenZoekParameters)) } returns true
        every { taskService.listTasksForZaak(zaakUUID) } returns tasks
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the zaak destroy notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                """
                   the CMMN case is successfully deleted, the zaak is removed from the search index,
                   any signaleringen related to the zaak are deleted and a screen event is sent
               """
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    zaakProcessService.deleteInAllEngines(zaakUUID)
                    indexingService.removeZaak(zaakUUID)
                    indexingService.removeTaak(taskId)
                    eventingService.send(any<ScreenEvent>())
                }
                // signaleringen and signalering verzonden records should be deleted
                // both for the zaak and the related task
                verify(exactly = 2) {
                    signaleringService.deleteSignaleringen(any())
                    signaleringService.deleteSignaleringVerzonden(any())
                }
                signaleringZoekParametersSlot[0].run {
                    subjecttype shouldBe SignaleringSubject.ZAAK
                    subject shouldBe zaakUUID.toString()
                }
                signaleringZoekParametersSlot[1].run {
                    subjecttype shouldBe SignaleringSubject.TAAK
                    subject shouldBe tasks[0].id
                }
                signaleringVerzondenZoekParameters[0].run {
                    subjecttype shouldBe SignaleringSubject.ZAAK
                    subject shouldBe zaakUUID.toString()
                }
                signaleringVerzondenZoekParameters[1].run {
                    subjecttype shouldBe SignaleringSubject.TAAK
                    subject shouldBe tasks[0].id
                }
            }
        }
    }
    given("a request containing an authorization header and a rol notificatie for a zaakspecifiek geautoriseerde zaak") {
        val zaakUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/fakezaak/$zaakUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            resourceUrl = URI("https://example.com/fakezaak/$zaakUUID/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUri,
            action = Action.CREATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { zrcClientService.listZaakeigenschappen(zaakUUID) } returns listOf(
            createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, waarde = "true")
        )
        every { indexingService.addOrUpdateZaak(zaakUUID, false) } returns true
        every { indexingService.addOrUpdateTakenForZaak(zaakUUID) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the rol notificatie") {
            val response = receive(httpHeaders, notificatie)

            then("the taken and documenten are reindexed too, so their authorisation data is not stale") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaak(zaakUUID, false)
                    indexingService.addOrUpdateTakenForZaak(zaakUUID)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID)
                }
            }
        }
    }
    given("a request containing an authorization header and a rol notificatie for an ordinary zaak") {
        val zaakUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/fakezaak/$zaakUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            resourceUrl = URI("https://example.com/fakezaak/$zaakUUID/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUri,
            action = Action.CREATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { zrcClientService.listZaakeigenschappen(zaakUUID) } returns emptyList()
        every { indexingService.addOrUpdateZaak(zaakUUID, false) } returns true
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the rol notificatie") {
            val response = receive(httpHeaders, notificatie)

            then("only the zaak is reindexed") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) { indexingService.addOrUpdateZaak(zaakUUID, false) }
                verify(exactly = 0) {
                    indexingService.addOrUpdateTakenForZaak(zaakUUID)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID)
                }
            }
        }
    }
    given("a zaak notification that echoes a change a user made through ZAC") {
        val zaakUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/zaken/api/v1/zaken/$zaakUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            resourceUrl = zaakUri,
            mainResourceUrl = zaakUri,
            action = Action.UPDATE
        )
        val screenEvents = mutableListOf<ScreenEvent>()
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        val recordedWrite = mockk<RecordedWrite>()
        every {
            notificationEchoCorrelation.matchNotification(zaakUri, Action.UPDATE, notificatie.creationDateTime.toInstant())
        } returns recordedWrite
        every { recordedWrite.actorUsername } returns "fakeUsername"
        every { recordedWrite.originTabId } returns "fakeTabId"
        every { recordedWrite.isSentDirectly(any()) } returns false
        every { indexingService.addOrUpdateZaak(zaakUUID, any()) } returns true
        every { eventingService.send(capture(screenEvents)) } just Runs

        `when`("the notification is received") {
            receive(httpHeaders, notificatie)

            then("its screen event names the user who made the change, not the functionele gebruiker") {
                screenEvents.filter { it.objectType == ScreenEventType.ZAAK }.map { it.actorUsername } shouldBe
                    listOf("fakeUsername")
            }

            and("its screen event names the tab that made the change, so that this tab does not get it again") {
                screenEvents.filter { it.objectType == ScreenEventType.ZAAK }.map { it.originTabId } shouldBe
                    listOf("fakeTabId")
            }
        }
    }

    given("a zaak notification that echoes a change for which ZAC already sent the zaak event itself") {
        val zaakUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/zaken/api/v1/zaken/$zaakUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            resourceUrl = zaakUri,
            mainResourceUrl = zaakUri,
            action = Action.UPDATE
        )
        val recordedWrite = mockk<RecordedWrite>()
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every {
            notificationEchoCorrelation.matchNotification(zaakUri, Action.UPDATE, notificatie.creationDateTime.toInstant())
        } returns recordedWrite
        every { recordedWrite.isSentDirectly(ScreenEventType.ZAAK.updated(zaakUUID)) } returns true
        every { indexingService.addOrUpdateZaak(zaakUUID, true) } returns true

        `when`("the notification is received") {
            receive(httpHeaders, notificatie)

            then("the zaak is still reindexed") {
                verify(exactly = 1) { indexingService.addOrUpdateZaak(zaakUUID, true) }
            }

            and("the zaak event is not sent a second time") {
                verify(exactly = 0) { eventingService.send(ScreenEventType.ZAAK.updated(zaakUUID)) }
            }
        }
    }

    context("Receiving a notification body") {
        given("a body that is not JSON") {
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

            `when`("it is received") {
                val response = receive(httpHeaders, "fakeNotJson")

                then("it is refused with 400 and a problem that names no details of the exception") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    response.entity.toString() shouldContain "\"name\":\"nonFieldErrors\""
                    response.entity.toString() shouldNotContain "fakeNotJson"
                }
            }
        }

        given("a body with an unknown actie and without a hoofdObject") {
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

            `when`("it is received") {
                val response = receive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "resource": "zaak",
                            "resourceUrl": "https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}",
                            "actie": "fakeActie",
                            "aanmaakdatum": "2026-11-29T12:00:00.000Z"
                        }
                    """.trimIndent()
                )

                then("it is refused with 400 and nothing is handled") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    verify(exactly = 0) { indexingService.addOrUpdateZaak(any(), any()) }
                }
            }
        }

        given("a well-formed zaakcontactmoment body, a resource that ZAC does not handle") {
            val zaakUUID = UUID.randomUUID()
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

            `when`("it is received") {
                val response = receive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "resource": "zaakcontactmoment",
                            "resourceUrl": "https://example.com/zaken/api/v1/zaakcontactmomenten/${UUID.randomUUID()}",
                            "actie": "create",
                            "aanmaakdatum": "2026-11-29T12:00:00.000Z",
                            "kenmerken": {}
                        }
                    """.trimIndent()
                )

                then("it is acknowledged with 204, so that Open Notificaties does not deliver it again") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                }

                and("it is not handled") {
                    verify(exactly = 0) {
                        indexingService.addOrUpdateZaak(any(), any())
                        eventingService.send(any<ScreenEvent>())
                    }
                }
            }
        }

        given("a well-formed body on a kanaal that ZAC does not know") {
            val zaakUUID = UUID.randomUUID()
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

            `when`("it is received") {
                val response = receive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "verzoeken",
                            "hoofdObject": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "resource": "zaak",
                            "resourceUrl": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "actie": "create",
                            "aanmaakdatum": "2026-12-12T10:00:00Z"
                        }
                    """.trimIndent()
                )

                then("it is acknowledged with 204 and not handled, so that an unknown kanaal is ignored") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) {
                        indexingService.addOrUpdateZaak(any(), any())
                        eventingService.send(any<ScreenEvent>())
                    }
                }
            }
        }

        given("a well-formed body with an actie that ZAC does not know") {
            val zaakUUID = UUID.randomUUID()
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

            `when`("it is received") {
                val response = receive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "resource": "zaak",
                            "resourceUrl": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "actie": "archive",
                            "aanmaakdatum": "2026-12-12T10:00:00Z"
                        }
                    """.trimIndent()
                )

                then("it is acknowledged with 204 and not handled, so that an unknown actie is ignored") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) {
                        indexingService.addOrUpdateZaak(any(), any())
                        eventingService.send(any<ScreenEvent>())
                    }
                }
            }
        }

        given("a zaak update body whose aanmaakdatum has no fraction digits") {
            val zaakUUID = UUID.randomUUID()
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
            every { indexingService.addOrUpdateZaak(zaakUUID, true) } returns true
            every { eventingService.send(any<ScreenEvent>()) } just Runs

            `when`("it is received") {
                val response = receive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "resource": "zaak",
                            "resourceUrl": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "actie": "update",
                            "aanmaakdatum": "2026-12-12T10:00:00Z"
                        }
                    """.trimIndent()
                )

                then("it is handled, because any ISO 8601 date-time with an offset is accepted") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) { indexingService.addOrUpdateZaak(zaakUUID, true) }
                }
            }
        }

        given("a zaak update body whose aanmaakdatum has no offset") {
            val zaakUUID = UUID.randomUUID()
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

            `when`("it is received") {
                val response = receive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "resource": "zaak",
                            "resourceUrl": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "actie": "update",
                            "aanmaakdatum": "2026-12-12T10:00:00"
                        }
                    """.trimIndent()
                )

                then("it is refused with 400, because a date-time without an offset names no moment in time") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    verify(exactly = 0) { indexingService.addOrUpdateZaak(any(), any()) }
                }
            }
        }

        given("a body with a JSON null hoofdObject") {
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

            `when`("it is received") {
                val response = receive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": null,
                            "resource": "zaak",
                            "resourceUrl": "https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}",
                            "actie": "create",
                            "aanmaakdatum": "2026-11-29T12:00:00.000Z"
                        }
                    """.trimIndent()
                )

                then("it is refused with 400") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                }
            }
        }

        given("a body without the authorization header") {
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns null

            `when`("it is received") {
                val response = receive(httpHeaders, "fakeNotJson")

                then("it is refused with 403 before the body is read") {
                    response.status shouldBe Response.Status.FORBIDDEN.statusCode
                }
            }
        }

        given("a valid zaak update body") {
            val zaakUUID = UUID.randomUUID()
            every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
            every { indexingService.addOrUpdateZaak(zaakUUID, true) } returns true
            every { eventingService.send(any<ScreenEvent>()) } just Runs

            `when`("it is received") {
                val response = receive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "resource": "zaak",
                            "resourceUrl": "https://example.com/zaken/api/v1/zaken/$zaakUUID",
                            "actie": "partial_update",
                            "aanmaakdatum": "2026-11-29T12:00:00.000Z",
                            "kenmerken": {}
                        }
                    """.trimIndent()
                )

                then("it is handled") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) { indexingService.addOrUpdateZaak(zaakUUID, true) }
                }
            }
        }
    }

    given("a zaak notification that Open Notificaties delivers twice") {
        val zaakUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/zaken/api/v1/zaken/$zaakUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            resourceUrl = zaakUri,
            mainResourceUrl = zaakUri,
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { indexingService.addOrUpdateZaak(zaakUUID, true) } returns true
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("both deliveries are received") {
            val responses = List(2) { receive(httpHeaders, notificatie.copy()) }

            then("both are answered with 204, so that Open Notificaties stops delivering it") {
                responses.map { it.status } shouldBe List(2) { Response.Status.NO_CONTENT.statusCode }
            }

            and("it is handled once") {
                verify(exactly = 1) { indexingService.addOrUpdateZaak(zaakUUID, true) }
            }
        }
    }

    given("a productaanvraag notification whose handling fails the first time") {
        val productaanvraagObjectUUID = UUID.randomUUID()
        val notificatie = createNotificatie(
            resourceUrl = URI("https://example.com/fakeproductaanvraag/$productaanvraagObjectUUID")
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every {
            productaanvraagService.handleProductaanvraag(productaanvraagObjectUUID)
        } throws IllegalStateException("fakeExceptionMessage") andThen Unit

        `when`("it is received, and Open Notificaties delivers it again before it is handled again") {
            val responses = listOf(receive(httpHeaders, notificatie), receive(httpHeaders, notificatie.copy()))

            then("both deliveries are acknowledged, because ZAC stored the notification and tries it again itself") {
                responses.map { it.status } shouldBe List(2) { Response.Status.NO_CONTENT.statusCode }
            }

            and("it is still to be handled, after a delay, and the second delivery is not stored again") {
                with(receivedNotificationRepository.notifications.single { it.changeEvent.resourceUrl == notificatie.resourceUrl }) {
                    status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                    handlers.single { it.name == ChangeEventHandlerName.PRODUCTAANVRAAG }.status shouldBe
                        HandlerStatus.MISLUKT
                }
                verify(exactly = 1) { productaanvraagService.handleProductaanvraag(productaanvraagObjectUUID) }
            }
        }

        `when`("the delay has passed") {
            receive(httpHeaders, notificatie)
            receivedNotificationRepository.now = receivedNotificationRepository.now.plus(NotificationProcessor.retryDelay(1))
            notificationProcessor.processDue()

            then("only the failed productaanvraag handler runs again, and the notification is handled") {
                verify(exactly = 2) { productaanvraagService.handleProductaanvraag(productaanvraagObjectUUID) }
                receivedNotificationRepository.notifications
                    .single { it.changeEvent.resourceUrl == notificatie.resourceUrl }
                    .status shouldBe ReceivedNotificationStatus.VERWERKT
            }
        }
    }

    given("a request containing an authorization header and a rol destroy notificatie for an existing zaak") {
        val zaakUUID = UUID.randomUUID()
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            resourceUrl = URI("https://example.com/fakezaak/$zaakUUID/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = URI("https://example.com/fakezaak/$zaakUUID"),
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID) } returns 1
        every { zrcClientService.listZaakeigenschappen(zaakUUID) } returns emptyList()
        every { indexingService.addOrUpdateZaak(zaakUUID, false) } returns true
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the rol destroy notificatie") {
            val response = receive(httpHeaders, notificatie)

            then("the zaak signaleringen of users who are no longer behandelaar of the zaak are deleted") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) { signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID) }
            }
        }
    }
    given("a request containing an authorization header and a rol destroy notificatie for a zaak that no longer exists") {
        val zaakUUID = UUID.randomUUID()
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            resourceUrl = URI("https://example.com/fakezaak/$zaakUUID/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = URI("https://example.com/fakezaak/$zaakUUID"),
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every {
            signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID)
        } throws NotFoundException("fakeNotFound")
        every { zrcClientService.listZaakeigenschappen(zaakUUID) } returns emptyList()
        every { indexingService.addOrUpdateZaak(zaakUUID, false) } returns true
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the rol destroy notificatie") {
            val response = receive(httpHeaders, notificatie)

            then("no signaleringen are deleted and the rest of the notification is still handled") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) { indexingService.addOrUpdateZaak(zaakUUID, false) }
            }
        }
    }
    given("a request containing an authorization header and a notificatie for a ZAAK_GEAUTORISEERD zaakeigenschap update") {
        val zaakUUID = UUID.randomUUID()
        val zaakeigenschapUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/fakezaak/$zaakUUID")
        val zaakeigenschapUri = URI("https://example.com/fakezaak/$zaakUUID/zaakeigenschappen/$zaakeigenschapUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            resourceUrl = zaakeigenschapUri,
            mainResourceUrl = zaakUri,
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every {
            zrcClientService.readZaakeigenschap(zaakUUID, zaakeigenschapUUID)
        } returns createZaakEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, uuid = zaakeigenschapUUID)
        every { indexingService.addOrUpdateZaakWithTaken(zaakUUID) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the zaakeigenschap update notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                "the zaak and its taken are reindexed in Solr, and the zaak's documenten are reindexed " +
                    "asynchronously, without waiting for that reindex to finish"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakWithTaken(zaakUUID)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID)
                }
            }
        }
    }
    given("a request containing an authorization header and a notificatie for a non-ZAAK_GEAUTORISEERD zaakeigenschap update") {
        val zaakUUID = UUID.randomUUID()
        val zaakeigenschapUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/fakezaak/$zaakUUID")
        val zaakeigenschapUri = URI("https://example.com/fakezaak/$zaakUUID/zaakeigenschappen/$zaakeigenschapUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            resourceUrl = zaakeigenschapUri,
            mainResourceUrl = zaakUri,
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every {
            zrcClientService.readZaakeigenschap(zaakUUID, zaakeigenschapUUID)
        } returns createZaakEigenschap(naam = "SOME_OTHER_EIGENSCHAP", uuid = zaakeigenschapUUID)
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the zaakeigenschap update notificatie") {
            val response = receive(httpHeaders, notificatie)

            then("neither the zaak nor its documenten are reindexed in Solr") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 0) {
                    indexingService.addOrUpdateZaak(any(), any())
                    indexingService.addOrUpdateZaakWithTaken(any())
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(any())
                }
            }
        }
    }
    given("a request containing an authorization header and a zaakeigenschap destroy notificatie") {
        val zaakUUID = UUID.randomUUID()
        val zaakeigenschapUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/fakezaak/$zaakUUID")
        val zaakeigenschapUri = URI("https://example.com/fakezaak/$zaakUUID/zaakeigenschappen/$zaakeigenschapUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            resourceUrl = zaakeigenschapUri,
            mainResourceUrl = zaakUri,
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { indexingService.addOrUpdateZaakWithTaken(zaakUUID) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the zaakeigenschap destroy notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                "the zaak and its taken are reindexed in Solr, and the zaak's documenten are reindexed " +
                    "asynchronously, without reading the (now deleted) zaakeigenschap"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakWithTaken(zaakUUID)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID)
                }
                verify(exactly = 0) {
                    zrcClientService.readZaakeigenschap(any(), any())
                }
            }
        }
    }
    given(
        "a request containing an authorization header and a zaakeigenschap update notificatie for a " +
            "zaakeigenschap that has already been deleted"
    ) {
        val zaakUUID = UUID.randomUUID()
        val zaakeigenschapUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/fakezaak/$zaakUUID")
        val zaakeigenschapUri = URI("https://example.com/fakezaak/$zaakUUID/zaakeigenschappen/$zaakeigenschapUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            resourceUrl = zaakeigenschapUri,
            mainResourceUrl = zaakUri,
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every {
            zrcClientService.readZaakeigenschap(zaakUUID, zaakeigenschapUUID)
        } throws NotFoundException()
        every { indexingService.addOrUpdateZaakWithTaken(zaakUUID) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the zaakeigenschap update notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                "the zaak and its taken are reindexed in Solr, and the zaak's documenten are reindexed " +
                    "asynchronously, the same as for a destroy notificatie"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakWithTaken(zaakUUID)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID)
                }
            }
        }
    }
    given(
        "a request containing an authorization header and a zaakeigenschap update notificatie for which " +
            "reading the zaakeigenschap from ZGW fails with a transient error"
    ) {
        val zaakUUID = UUID.randomUUID()
        val zaakeigenschapUUID = UUID.randomUUID()
        val zaakUri = URI("https://example.com/fakezaak/$zaakUUID")
        val zaakeigenschapUri = URI("https://example.com/fakezaak/$zaakUUID/zaakeigenschappen/$zaakeigenschapUUID")
        val notificatie = createNotificatie(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAKEIGENSCHAP,
            resourceUrl = zaakeigenschapUri,
            mainResourceUrl = zaakUri,
            action = Action.UPDATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every {
            zrcClientService.readZaakeigenschap(zaakUUID, zaakeigenschapUUID)
        } throws ServiceUnavailableException()
        every { indexingService.addOrUpdateZaakWithTaken(zaakUUID) } just Runs
        every { indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("notificatieReceive is called with the zaakeigenschap update notificatie") {
            val response = receive(httpHeaders, notificatie)

            then(
                "the zaak and its taken are reindexed in Solr defensively, and the zaak's documenten are " +
                    "reindexed asynchronously, instead of silently skipping the reindex"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    indexingService.addOrUpdateZaakWithTaken(zaakUUID)
                    indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUUID)
                }
            }
        }
    }
    given("A 'create informatieobject' notification") {
        val informatieobjectUUID = UUID.randomUUID()
        val informatieobjectURI = URI("https://example.com/fakezaak/$informatieobjectUUID")
        val notificatie = createNotificatie(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            resourceUrl = informatieobjectURI,
            action = Action.CREATE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { indexingService.addOrUpdateInformatieobject(informatieobjectUUID) } just Runs
        every { inboxDocumentService.create(informatieobjectUUID) } returns mockk<InboxDocument>()

        `when`("the notification is handled") {
            val response = receive(httpHeaders, notificatie)

            then(
                "an inbox document is created, the informatieobject is added to the search index, and no screen event is sent"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    indexingService.addOrUpdateInformatieobject(informatieobjectUUID)
                }
                verify(exactly = 0) {
                    // no screen event should be sent because it concerns a 'create' action
                    // (no websocket can be listening for events on a resource that does not yet exis)
                    eventingService.send(any<ScreenEvent>())
                }
            }
        }
    }
    given("A 'destroy informatieobject' notification") {
        val informatieobjectUUID = UUID.randomUUID()
        val informatieobjectURI = URI("https://example.com/fakezaak/$informatieobjectUUID")
        val notificatie = createNotificatie(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            resourceUrl = informatieobjectURI,
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { indexingService.removeInformatieobject(informatieobjectUUID) } just Runs
        every { inboxDocumentService.deleteIfExists(informatieobjectUUID) } just Runs
        every { detachedDocumentService.deleteIfExists(informatieobjectUUID) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("the notification is handled") {
            val response = receive(httpHeaders, notificatie)

            then(
                "the informatieobject is removed from the search index, its inbox document and detached " +
                    "document are deleted if they exist, and a screen event is sent"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    indexingService.removeInformatieobject(informatieobjectUUID)
                    inboxDocumentService.deleteIfExists(informatieobjectUUID)
                    detachedDocumentService.deleteIfExists(informatieobjectUUID)
                    eventingService.send(any<ScreenEvent>())
                }
            }
        }
    }
    given(
        "a 'destroy informatieobject' notification for which deleting the inbox document fails " +
            "with a runtime exception"
    ) {
        val informatieobjectUUID = UUID.randomUUID()
        val informatieobjectURI = URI("https://example.com/fakezaak/$informatieobjectUUID")
        val notificatie = createNotificatie(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            resourceUrl = informatieobjectURI,
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { indexingService.removeInformatieobject(informatieobjectUUID) } just Runs
        every { inboxDocumentService.deleteIfExists(informatieobjectUUID) } throws ServiceUnavailableException()
        every { detachedDocumentService.deleteIfExists(informatieobjectUUID) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("the notification is handled") {
            val response = receive(httpHeaders, notificatie)

            then(
                "the exception is swallowed and the detached document is still deleted if it exists"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    inboxDocumentService.deleteIfExists(informatieobjectUUID)
                    detachedDocumentService.deleteIfExists(informatieobjectUUID)
                }
            }
        }
    }
    given(
        "a 'destroy informatieobject' notification for which deleting the detached document fails " +
            "with a runtime exception"
    ) {
        val informatieobjectUUID = UUID.randomUUID()
        val informatieobjectURI = URI("https://example.com/fakezaak/$informatieobjectUUID")
        val notificatie = createNotificatie(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            resourceUrl = informatieobjectURI,
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET
        every { indexingService.removeInformatieobject(informatieobjectUUID) } just Runs
        every { inboxDocumentService.deleteIfExists(informatieobjectUUID) } just Runs
        every { detachedDocumentService.deleteIfExists(informatieobjectUUID) } throws ServiceUnavailableException()
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("the notification is handled") {
            val response = receive(httpHeaders, notificatie)

            then(
                "the exception is swallowed and a 'no content' response is still returned, " +
                    "instead of the notification handling as a whole failing"
            ) {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) {
                    inboxDocumentService.deleteIfExists(informatieobjectUUID)
                    detachedDocumentService.deleteIfExists(informatieobjectUUID)
                }
            }
        }
    }
    given(
        "a 'destroy informatieobject' notification on the TEST channel used to check whether the callback " +
            "URL is active"
    ) {
        val informatieobjectUUID = UUID.randomUUID()
        val informatieobjectURI = URI("https://example.com/fakezaak/$informatieobjectUUID")
        val notificatie = createNotificatie(
            channel = Channel.TEST,
            resource = Resource.INFORMATIEOBJECT,
            resourceUrl = informatieobjectURI,
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

        `when`("the notification is handled") {
            val response = receive(httpHeaders, notificatie)

            then("neither the inbox document nor the detached document is deleted") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 0) {
                    inboxDocumentService.deleteIfExists(informatieobjectUUID)
                    detachedDocumentService.deleteIfExists(informatieobjectUUID)
                }
            }
        }
    }

    given("a 'destroy' notification on the INFORMATIEOBJECTEN channel for a resource other than an informatieobject") {
        val notificatie = createNotificatie(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.GEBRUIKSRECHTEN,
            resourceUrl = URI("https://example.com/fakegebruiksrechten/${UUID.randomUUID()}"),
            action = Action.DELETE
        )
        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

        `when`("the notification is handled") {
            val response = receive(httpHeaders, notificatie)

            then("neither the inbox document nor the detached document is deleted") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 0) {
                    inboxDocumentService.deleteIfExists(any<UUID>())
                    detachedDocumentService.deleteIfExists(any<UUID>())
                }
            }
        }
    }

    given("A test callback url notification") {
        val notification = createNotificatie(
            channel = Channel.TEST,
            resource = Resource.TEST
        )

        every { httpHeaders.getHeaderString(eq(HttpHeaders.AUTHORIZATION)) } returns SECRET

        `when`("the notification is handled") {
            val response = receive(httpHeaders, notification)

            then("a response is returned") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
            }

            and("no processing happens") {
                verify(exactly = 0) {
                    indexingService.removeInformatieobject(any())
                    eventingService.send(any<ScreenEvent>())
                    zaakProcessService.deleteInAllEngines(any())
                    indexingService.removeZaak(any())
                    indexingService.removeTaak(any())
                    eventingService.send(any<ScreenEvent>())
                    signaleringService.deleteSignaleringen(any())
                    signaleringService.deleteSignaleringVerzonden(any())
                    inboxDocumentService.deleteIfExists(any<UUID>())
                    detachedDocumentService.deleteIfExists(any<UUID>())
                }
            }
        }
    }
})
