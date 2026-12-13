/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.Response
import nl.info.zac.log.LogCapture
import nl.info.zac.notification.handler.ChangeEventHandler
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotificationRepository
import nl.info.zac.notification.inbox.StoreOutcome
import nl.info.zac.notification.inbox.deliveryIdentity
import java.net.URI
import java.time.Instant
import java.util.UUID

private const val SECRET = "fakeSecret"

class NotificationReceiverTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val changeEventHandlers = mockk<ChangeEventHandlers>()
    val receivedNotificationRepository = mockk<ReceivedNotificationRepository>()
    val notificationProcessor = mockk<NotificationProcessor>()
    val httpHeaders = mockk<HttpHeaders>()
    val indexingChangeEventHandler = mockk<ChangeEventHandler>()
    val screenEventChangeEventHandler = mockk<ChangeEventHandler>()
    val notificationReceiver = NotificationReceiver(
        changeEventHandlers = changeEventHandlers,
        receivedNotificationRepository = receivedNotificationRepository,
        notificationProcessor = notificationProcessor,
        secret = SECRET
    )
    val zaakUUID = UUID.randomUUID()
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUUID")
    val zaakNotification = createNotificatie(
        channel = Channel.ZAKEN,
        resource = Resource.ZAAK,
        action = Action.UPDATE,
        resourceUrl = zaakUrl,
        properties = mutableMapOf("bronorganisatie" to "fakeBronorganisatie")
    )

    fun givenAnAuthorizedRequest() {
        every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
    }

    fun givenAnAuthorizedJsonRequest() {
        givenAnAuthorizedRequest()
        every { httpHeaders.getHeaderString(HttpHeaders.CONTENT_TYPE) } returns "application/json"
    }

    fun givenTheIndexingHandlerApplies() {
        every { changeEventHandlers.applyingTo(any()) } returns listOf(indexingChangeEventHandler)
        every { indexingChangeEventHandler.name } returns ChangeEventHandlerName.INDEXING
    }

    context("Storing a notification") {
        given("A notification to which two handlers apply") {
            givenAnAuthorizedRequest()
            val changeEvent = zaakNotification.toChangeEvent()
            val handlerNames = listOf(ChangeEventHandlerName.INDEXING, ChangeEventHandlerName.SCREEN_EVENTS)
            every {
                changeEventHandlers.applyingTo(changeEvent)
            } returns listOf(indexingChangeEventHandler, screenEventChangeEventHandler)
            every { indexingChangeEventHandler.name } returns ChangeEventHandlerName.INDEXING
            every { screenEventChangeEventHandler.name } returns ChangeEventHandlerName.SCREEN_EVENTS
            every {
                receivedNotificationRepository.store(zaakNotification.deliveryIdentity(), changeEvent, handlerNames)
            } returns StoreOutcome.STORED
            every { notificationProcessor.wakeUp() } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)

                then("it is stored with the handlers that apply, and acknowledged with 204 before it is handled") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) {
                        receivedNotificationRepository.store(zaakNotification.deliveryIdentity(), changeEvent, handlerNames)
                    }
                    verify(exactly = 0) {
                        indexingChangeEventHandler.handle(any())
                        screenEventChangeEventHandler.handle(any())
                    }
                }

                and("the worker is woken up, so that it handles the notification at once") {
                    verify(exactly = 1) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A notification that was received before") {
            givenAnAuthorizedRequest()
            givenTheIndexingHandlerApplies()
            every { receivedNotificationRepository.store(any(), any(), any()) } returns StoreOutcome.ALREADY_RECEIVED

            `when`("Open Notificaties delivers it again") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)

                then("it is acknowledged with 204, and the worker is not woken up because there is nothing new to handle") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A notification that failed for good") {
            givenAnAuthorizedRequest()
            givenTheIndexingHandlerApplies()
            every { receivedNotificationRepository.store(any(), any(), any()) } returns StoreOutcome.SCHEDULED_AGAIN
            every { notificationProcessor.wakeUp() } just Runs

            `when`("Open Notificaties delivers it again") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)

                then("it is acknowledged with 204, and the worker is woken up to handle it again") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A notification that cannot be stored, because the database fails") {
            givenAnAuthorizedRequest()
            givenTheIndexingHandlerApplies()
            every {
                receivedNotificationRepository.store(any(), any(), any())
            } throws IllegalStateException("fakeDatabaseFailure")

            `when`("it is received") {
                val exception = shouldThrow<IllegalStateException> {
                    notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)
                }

                then("the failure reaches Open Notificaties, so that it delivers the notification again") {
                    exception.message shouldBe "fakeDatabaseFailure"
                    verify(exactly = 0) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A notification on the test kanaal, with which Open Notificaties checks an abonnement") {
            givenAnAuthorizedRequest()
            val testNotification = createNotificatie(channel = Channel.TEST, resource = Resource.TEST)
            every { changeEventHandlers.applyingTo(testNotification.toChangeEvent()) } returns emptyList()
            every {
                receivedNotificationRepository.store(any(), any(), emptyList())
            } returns StoreOutcome.STORED_WITHOUT_HANDLERS

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, testNotification)

                then("it is acknowledged with 204, and the worker is not woken up because no handler applies") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A notification with a kenmerk that holds a name") {
            givenAnAuthorizedRequest()
            val notification = createNotificatie(
                channel = Channel.BESLUITTYPEN,
                resource = Resource.BESLUITTYPE,
                resourceUrl = URI("https://example.com/catalogi/api/v1/besluittypen/${UUID.randomUUID()}"),
                action = Action.UPDATE,
                properties = mutableMapOf("naam" to "Jan Jansen")
            )
            every { changeEventHandlers.applyingTo(notification.toChangeEvent()) } returns emptyList()
            every {
                receivedNotificationRepository.store(any(), any(), emptyList())
            } returns StoreOutcome.STORED_WITHOUT_HANDLERS

            `when`("it is received") {
                val records = LogCapture(NotificationReceiver::class).use { logCapture ->
                    notificationReceiver.notificatieReceive(httpHeaders, notification)
                    logCapture.records
                }

                then(
                    "the notification is logged with its channel, resource URL, action and store outcome, and " +
                        "without its kenmerken"
                ) {
                    with(records.first { it.message == "Received notification" }) {
                        fields["channel"] shouldBe "BESLUITTYPEN"
                        fields["resourceUrl"] shouldBe notification.resourceUrl.toString()
                        fields["action"] shouldBe "UPDATE"
                        fields["storeOutcome"] shouldBe "STORED_WITHOUT_HANDLERS"
                        containsAnywhere("naam") shouldBe false
                        containsAnywhere("Jan Jansen") shouldBe false
                    }
                }
            }
        }
    }

    context("Receiving a notification body") {
        given("A request without the authorization header") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns null

            `when`("a notification is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)

                then("it is refused with 403 and not stored") {
                    response.status shouldBe Response.Status.FORBIDDEN.statusCode
                    verify(exactly = 0) { receivedNotificationRepository.store(any(), any(), any()) }
                }
            }

            `when`("a body is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "fakeNotJson")

                then("it is refused with 403 before the body is read") {
                    response.status shouldBe Response.Status.FORBIDDEN.statusCode
                }
            }
        }

        given("A body that is not JSON") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "fakeNotJson")

                then("it is refused with 400 and a problem that names no details of the exception") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    response.entity.toString() shouldContain "\"name\":\"nonFieldErrors\""
                    response.entity.toString() shouldNotContain "fakeNotJson"
                }
            }
        }

        given("A body with an unknown actie and without a hoofdObject") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "resource": "zaak",
                            "resourceUrl": "$zaakUrl",
                            "actie": "fakeActie",
                            "aanmaakdatum": "2026-11-29T12:00:00.000Z"
                        }
                    """.trimIndent()
                )

                then("it is refused with 400 and nothing is stored") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    verify(exactly = 0) { receivedNotificationRepository.store(any(), any(), any()) }
                }
            }
        }

        given("A body with a JSON null hoofdObject") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": null,
                            "resource": "zaak",
                            "resourceUrl": "$zaakUrl",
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

        given("A well-formed zaakcontactmoment body, a resource that ZAC does not handle") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "$zaakUrl",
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

                and("it is not stored") {
                    verify(exactly = 0) { receivedNotificationRepository.store(any(), any(), any()) }
                }
            }
        }

        given("A well-formed body on a kanaal that ZAC does not know") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "verzoeken",
                            "hoofdObject": "$zaakUrl",
                            "resource": "zaak",
                            "resourceUrl": "$zaakUrl",
                            "actie": "create",
                            "aanmaakdatum": "2026-12-12T10:00:00Z"
                        }
                    """.trimIndent()
                )

                then("it is acknowledged with 204 and not stored, so that an unknown kanaal is ignored") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { receivedNotificationRepository.store(any(), any(), any()) }
                }
            }
        }

        given("A well-formed body with an actie that ZAC does not know") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "$zaakUrl",
                            "resource": "zaak",
                            "resourceUrl": "$zaakUrl",
                            "actie": "archive",
                            "aanmaakdatum": "2026-12-12T10:00:00Z"
                        }
                    """.trimIndent()
                )

                then("it is acknowledged with 204 and not stored, so that an unknown actie is ignored") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { receivedNotificationRepository.store(any(), any(), any()) }
                }
            }
        }

        given("A zaak update body whose aanmaakdatum has no fraction digits") {
            givenAnAuthorizedJsonRequest()
            givenTheIndexingHandlerApplies()
            every { receivedNotificationRepository.store(any(), any(), any()) } returns StoreOutcome.STORED
            every { notificationProcessor.wakeUp() } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "$zaakUrl",
                            "resource": "zaak",
                            "resourceUrl": "$zaakUrl",
                            "actie": "update",
                            "aanmaakdatum": "2026-12-12T10:00:00Z"
                        }
                    """.trimIndent()
                )

                then("it is stored, because any ISO 8601 date-time with an offset is accepted") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) {
                        receivedNotificationRepository.store(
                            any(),
                            match {
                                it.resourceUrl == zaakUrl &&
                                    it.creationDateTime.toInstant() == Instant.parse("2026-12-12T10:00:00Z")
                            },
                            listOf(ChangeEventHandlerName.INDEXING)
                        )
                    }
                }
            }
        }

        given("A zaak update body whose aanmaakdatum has no offset") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "$zaakUrl",
                            "resource": "zaak",
                            "resourceUrl": "$zaakUrl",
                            "actie": "update",
                            "aanmaakdatum": "2026-12-12T10:00:00"
                        }
                    """.trimIndent()
                )

                then("it is refused with 400, because a date-time without an offset names no moment in time") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    verify(exactly = 0) { receivedNotificationRepository.store(any(), any(), any()) }
                }
            }
        }

        given("A valid zaak partial_update body") {
            givenAnAuthorizedJsonRequest()
            givenTheIndexingHandlerApplies()
            every { receivedNotificationRepository.store(any(), any(), any()) } returns StoreOutcome.STORED
            every { notificationProcessor.wakeUp() } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "zaken",
                            "hoofdObject": "$zaakUrl",
                            "resource": "zaak",
                            "resourceUrl": "$zaakUrl",
                            "actie": "partial_update",
                            "aanmaakdatum": "2026-11-29T12:00:00.000Z",
                            "kenmerken": {}
                        }
                    """.trimIndent()
                )

                then("it is stored as an update of the zaak") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) {
                        receivedNotificationRepository.store(
                            any(),
                            match {
                                it.channel == Channel.ZAKEN && it.resource == Resource.ZAAK &&
                                    it.resourceUrl == zaakUrl && it.action == Action.UPDATE
                            },
                            any()
                        )
                    }
                }
            }
        }
    }
})
