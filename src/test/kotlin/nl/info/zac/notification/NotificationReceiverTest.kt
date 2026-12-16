/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.instanceOf
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import jakarta.servlet.http.HttpSession
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.Response
import nl.info.client.zgw.shared.exception.ZgwValidationErrorException
import nl.info.client.zgw.shared.model.createValidationZgwError
import nl.info.zac.log.LogCapture
import nl.info.zac.notification.handler.ChangeEventHandler
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.notification.handler.ChangeEventHandlers
import java.net.URI
import java.time.Instant
import java.util.UUID
import java.util.logging.Level

private const val SECRET = "fakeSecret"

class NotificationReceiverTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val changeEventHandlers = mockk<ChangeEventHandlers>()
    val httpHeaders = mockk<HttpHeaders>()
    val httpSession = mockk<HttpSession>(relaxed = true)
    val httpSessionInstance = mockk<Instance<HttpSession>>()
    val receivedNotificationStore = mockk<ReceivedNotificationStore>()
    val indexingChangeEventHandler = mockk<ChangeEventHandler>()
    val screenEventChangeEventHandler = mockk<ChangeEventHandler>()
    val productaanvraagChangeEventHandler = mockk<ChangeEventHandler>()
    val notificationReceiver = NotificationReceiver(
        changeEventHandlers = changeEventHandlers,
        secret = SECRET,
        httpSession = httpSessionInstance,
        receivedNotificationStore = receivedNotificationStore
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

    fun givenAnAuthorizedFirstDelivery() {
        every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
        every { httpSessionInstance.get() } returns httpSession
        every { receivedNotificationStore.register(any()) } returns NotificationReceipt.FIRST
    }

    context("Handling a notification") {
        given("A notification to which two handlers apply") {
            givenAnAuthorizedFirstDelivery()
            val changeEvent = zaakNotification.toChangeEvent()
            every {
                changeEventHandlers.applyingTo(changeEvent)
            } returns listOf(indexingChangeEventHandler, screenEventChangeEventHandler)
            every { indexingChangeEventHandler.handle(changeEvent) } just Runs
            every { screenEventChangeEventHandler.handle(changeEvent) } just Runs
            every { receivedNotificationStore.markHandled(zaakNotification) } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)

                then("each handler handles its change event, and the notification is acknowledged with 204") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) {
                        indexingChangeEventHandler.handle(changeEvent)
                        screenEventChangeEventHandler.handle(changeEvent)
                    }
                }

                and("it is stored as handled, so that a second delivery is not handled again") {
                    verify(exactly = 1) { receivedNotificationStore.markHandled(zaakNotification) }
                }
            }
        }

        given("A notification for which a handler other than the productaanvraag handler fails") {
            givenAnAuthorizedFirstDelivery()
            val changeEvent = zaakNotification.toChangeEvent()
            every {
                changeEventHandlers.applyingTo(changeEvent)
            } returns listOf(indexingChangeEventHandler, screenEventChangeEventHandler)
            every { indexingChangeEventHandler.name } returns ChangeEventHandlerName.INDEXING
            every { indexingChangeEventHandler.handle(changeEvent) } throws IllegalStateException("fakeSolrFailure")
            every { screenEventChangeEventHandler.handle(changeEvent) } just Runs
            every { receivedNotificationStore.markHandled(zaakNotification) } just Runs

            `when`("it is received") {
                val (response, records) = LogCapture(NotificationReceiver::class).use { logCapture ->
                    notificationReceiver.notificatieReceive(httpHeaders, zaakNotification) to logCapture.records
                }

                then("the handlers after it still run, and the notification is acknowledged with 204") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) { screenEventChangeEventHandler.handle(changeEvent) }
                }

                and("the failure is logged as a warning that names the handler") {
                    with(records.single { it.message == "Failed to handle notification" }) {
                        level shouldBe Level.WARNING
                        fields["handler"] shouldBe "indexing"
                        thrown?.message shouldBe "fakeSolrFailure"
                    }
                }
            }
        }

        given("A notification for which the productaanvraag handler fails") {
            givenAnAuthorizedFirstDelivery()
            val productaanvraagNotification = createNotificatie(
                resourceUrl = URI("https://example.com/objects/api/v2/objects/${UUID.randomUUID()}")
            )
            val changeEvent = productaanvraagNotification.toChangeEvent()
            every {
                changeEventHandlers.applyingTo(changeEvent)
            } returns listOf(productaanvraagChangeEventHandler, screenEventChangeEventHandler)
            every { productaanvraagChangeEventHandler.name } returns ChangeEventHandlerName.PRODUCTAANVRAAG
            every {
                productaanvraagChangeEventHandler.handle(changeEvent)
            } throws ZgwValidationErrorException(createValidationZgwError())
            every { screenEventChangeEventHandler.handle(changeEvent) } just Runs
            every { receivedNotificationStore.forget(productaanvraagNotification) } just Runs

            `when`("it is received") {
                val (response, records) = LogCapture(NotificationReceiver::class).use { logCapture ->
                    notificationReceiver.notificatieReceive(httpHeaders, productaanvraagNotification) to
                        logCapture.records
                }

                then("the handlers after it still run") {
                    verify(exactly = 1) { screenEventChangeEventHandler.handle(changeEvent) }
                }

                and(
                    """
                    Open Notificaties gets a 500, also for a validation error of Open Zaak that the exception mapper
                    would answer with a 400, so that it delivers the notification again
                    """
                ) {
                    response.status shouldBe Response.Status.INTERNAL_SERVER_ERROR.statusCode
                }

                and("the failure is logged as a warning that names the handler") {
                    with(records.single { it.message == "Failed to handle notification" }) {
                        level shouldBe Level.WARNING
                        fields["handler"] shouldBe "productaanvraag"
                        thrown shouldBe instanceOf<ZgwValidationErrorException>()
                    }
                }

                and("the notification is forgotten instead of stored as handled, so that the next delivery is handled") {
                    verify(exactly = 1) { receivedNotificationStore.forget(productaanvraagNotification) }
                    verify(exactly = 0) { receivedNotificationStore.markHandled(any()) }
                }
            }
        }

        given("A notification on the test kanaal, with which Open Notificaties checks an abonnement") {
            givenAnAuthorizedFirstDelivery()
            val testNotification = createNotificatie(channel = Channel.TEST, resource = Resource.TEST)
            every { changeEventHandlers.applyingTo(testNotification.toChangeEvent()) } returns emptyList()
            every { receivedNotificationStore.markHandled(testNotification) } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, testNotification)

                then("it is acknowledged with 204") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                }
            }
        }

        given("A notification with a kenmerk that holds a name") {
            givenAnAuthorizedFirstDelivery()
            val notification = createNotificatie(
                channel = Channel.BESLUITTYPEN,
                resource = Resource.BESLUITTYPE,
                resourceUrl = URI("https://example.com/catalogi/api/v1/besluittypen/${UUID.randomUUID()}"),
                action = Action.UPDATE,
                properties = mutableMapOf("naam" to "Jan Jansen")
            )
            every { changeEventHandlers.applyingTo(notification.toChangeEvent()) } returns emptyList()
            every { receivedNotificationStore.markHandled(notification) } just Runs

            `when`("it is received") {
                val records = LogCapture(NotificationReceiver::class).use { logCapture ->
                    notificationReceiver.notificatieReceive(httpHeaders, notification)
                    logCapture.records
                }

                then("the notification is logged with its channel, resource URL and action, and without its kenmerken") {
                    with(records.first { it.message == "Received notification" }) {
                        fields["channel"] shouldBe "BESLUITTYPEN"
                        fields["resourceUrl"] shouldBe notification.resourceUrl.toString()
                        fields["action"] shouldBe "UPDATE"
                        containsAnywhere("naam") shouldBe false
                        containsAnywhere("Jan Jansen") shouldBe false
                    }
                }
            }
        }
    }

    context("Receiving a notification again") {
        given("A notification that was already handled") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
            every { httpSessionInstance.get() } returns httpSession
            every { receivedNotificationStore.register(zaakNotification) } returns NotificationReceipt.HANDLED

            `when`("Open Notificaties delivers it again") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)

                then("it is acknowledged with 204 and not handled again") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { changeEventHandlers.applyingTo(any()) }
                }
            }
        }

        given("A notification whose first delivery is still being handled") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
            every { httpSessionInstance.get() } returns httpSession
            every { receivedNotificationStore.register(zaakNotification) } returns NotificationReceipt.IN_PROGRESS

            `when`("Open Notificaties delivers it again") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)

                then(
                    """
                    it is answered with 503 instead of being acknowledged as handled, so that Open Notificaties delivers
                    it again in case the first handling fails
                    """
                ) {
                    response.status shouldBe Response.Status.SERVICE_UNAVAILABLE.statusCode
                    verify(exactly = 0) { changeEventHandlers.applyingTo(any()) }
                }
            }
        }
    }

    context("Receiving a notification body") {
        given("A request without the authorization header") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns null

            `when`("a notification is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotification)

                then("it is refused with 403 and not handled") {
                    response.status shouldBe Response.Status.FORBIDDEN.statusCode
                    verify(exactly = 0) { changeEventHandlers.applyingTo(any()) }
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
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "fakeNotJson")

                then("it is refused with 400 and no details of the exception") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    response.entity shouldBe null
                }
            }
        }

        given("A body with an unknown actie and without a hoofdObject") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET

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

                then("it is refused with 400 and nothing is handled") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    verify(exactly = 0) { changeEventHandlers.applyingTo(any()) }
                }
            }
        }

        given("A body with a JSON null hoofdObject") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET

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
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET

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

                and("it is not handled") {
                    verify(exactly = 0) { changeEventHandlers.applyingTo(any()) }
                }
            }
        }

        given("A well-formed body on a kanaal that ZAC does not know") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET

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

                then("it is acknowledged with 204 and not handled, so that an unknown kanaal is ignored") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { changeEventHandlers.applyingTo(any()) }
                }
            }
        }

        given("A well-formed body with an actie that ZAC does not know") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET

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

                then("it is acknowledged with 204 and not handled, so that an unknown actie is ignored") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { changeEventHandlers.applyingTo(any()) }
                }
            }
        }

        given("A zaak update body whose aanmaakdatum has no fraction digits") {
            givenAnAuthorizedFirstDelivery()
            every { changeEventHandlers.applyingTo(any()) } returns listOf(indexingChangeEventHandler)
            every { indexingChangeEventHandler.handle(any()) } just Runs
            every { receivedNotificationStore.markHandled(any()) } just Runs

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

                then("it is handled, because any ISO 8601 date-time with an offset is accepted") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) {
                        indexingChangeEventHandler.handle(
                            match {
                                it.resourceUrl == zaakUrl &&
                                    it.creationDateTime.toInstant() == Instant.parse("2026-12-12T10:00:00Z")
                            }
                        )
                    }
                }
            }
        }

        given("A zaak update body whose aanmaakdatum has no offset") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET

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
                    verify(exactly = 0) { changeEventHandlers.applyingTo(any()) }
                }
            }
        }

        given("A valid zaak partial_update body") {
            givenAnAuthorizedFirstDelivery()
            every { changeEventHandlers.applyingTo(any()) } returns listOf(indexingChangeEventHandler)
            every { indexingChangeEventHandler.handle(any()) } just Runs
            every { receivedNotificationStore.markHandled(any()) } just Runs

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

                then("it is handled as an update of the zaak") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) {
                        indexingChangeEventHandler.handle(
                            match {
                                it.channel == Channel.ZAKEN && it.resource == Resource.ZAAK &&
                                    it.resourceUrl == zaakUrl && it.action == Action.UPDATE
                            }
                        )
                    }
                }
            }
        }
    }
})
