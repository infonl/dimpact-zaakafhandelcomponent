/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.MockKMatcherScope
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
import nl.info.zac.notification.inbox.DeliveryIdentity
import nl.info.zac.notification.inbox.NotificationForm
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotificationRepository
import nl.info.zac.notification.inbox.StoreOutcome
import nl.info.zac.notification.inbox.changeKey
import nl.info.zac.notification.inbox.deliveryIdentity
import nl.info.zac.notification.intake.CloudEventReader
import nl.info.zac.notification.intake.NotificationReadResult
import java.net.URI
import java.time.ZonedDateTime
import java.util.UUID

private const val SECRET = "fakeSecret"

class NotificationReceiverTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val changeEventHandlers = mockk<ChangeEventHandlers>()
    val receivedNotificationRepository = mockk<ReceivedNotificationRepository>()
    val notificationProcessor = mockk<NotificationProcessor>()
    val cloudEventReader = mockk<CloudEventReader>()
    val httpHeaders = mockk<HttpHeaders>()
    val indexingChangeEventHandler = mockk<ChangeEventHandler>()
    val screenEventChangeEventHandler = mockk<ChangeEventHandler>()
    val notificationReceiver = NotificationReceiver(
        changeEventHandlers = changeEventHandlers,
        receivedNotificationRepository = receivedNotificationRepository,
        notificationProcessor = notificationProcessor,
        cloudEventReader = cloudEventReader,
        secret = SECRET
    )
    val zaakUUID = UUID.randomUUID()
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUUID")
    val zaakNotification = createNotificatie(
        channel = Channel.ZAKEN,
        resource = Resource.ZAAK,
        action = Action.UPDATE,
        resourceUrl = zaakUrl,
        creationDateTime = ZonedDateTime.parse("2026-12-12T10:00:00Z"),
        properties = mutableMapOf("bronorganisatie" to "fakeBronorganisatie")
    )
    val zaakNotificationBody = """
        {
            "kanaal": "zaken",
            "hoofdObject": "$zaakUrl",
            "resource": "zaak",
            "resourceUrl": "$zaakUrl",
            "actie": "update",
            "aanmaakdatum": "2026-12-12T10:00:00Z",
            "kenmerken": { "bronorganisatie": "fakeBronorganisatie" }
        }
    """.trimIndent()

    fun MockKMatcherScope.storeOfAnyNotification() =
        receivedNotificationRepository.store(identity = any(), changeEvent = any(), changeKey = any(), handlers = any())

    fun MockKMatcherScope.storeOfAnyNotificationWithoutHandlers() =
        receivedNotificationRepository.store(identity = any(), changeEvent = any(), changeKey = any(), handlers = emptyList())

    fun givenAnAuthorizedJsonRequest(contentType: String = "application/json") {
        every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
        every { httpHeaders.getHeaderString(HttpHeaders.CONTENT_TYPE) } returns contentType
    }

    fun givenAClassicNotification(contentType: String = "application/json") {
        givenAnAuthorizedJsonRequest(contentType)
        every { cloudEventReader.isBinary(httpHeaders) } returns false
    }

    fun givenTheIndexingHandlerApplies() {
        every { changeEventHandlers.applyingTo(any()) } returns listOf(indexingChangeEventHandler)
        every { indexingChangeEventHandler.name } returns ChangeEventHandlerName.INDEXING
    }

    context("Storing a notification") {
        given("A notification to which two handlers apply") {
            givenAClassicNotification()
            val changeEvent = zaakNotification.toChangeEvent()
            val handlerNames = listOf(ChangeEventHandlerName.INDEXING, ChangeEventHandlerName.SCREEN_EVENTS)
            every {
                changeEventHandlers.applyingTo(changeEvent)
            } returns listOf(indexingChangeEventHandler, screenEventChangeEventHandler)
            every { indexingChangeEventHandler.name } returns ChangeEventHandlerName.INDEXING
            every { screenEventChangeEventHandler.name } returns ChangeEventHandlerName.SCREEN_EVENTS
            every {
                receivedNotificationRepository.store(
                    identity = zaakNotification.deliveryIdentity(),
                    changeEvent = changeEvent,
                    changeKey = changeEvent.changeKey(),
                    handlers = handlerNames
                )
            } returns StoreOutcome.STORED
            every { notificationProcessor.wakeUp() } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotificationBody)

                then("it is stored with the handlers that apply, and acknowledged with 204 before it is handled") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    response.entity shouldBe null
                    verify(exactly = 1) {
                        receivedNotificationRepository.store(
                    identity = zaakNotification.deliveryIdentity(),
                    changeEvent = changeEvent,
                    changeKey = changeEvent.changeKey(),
                    handlers = handlerNames
                )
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

        given("A notification posted as application/json with a charset") {
            givenAClassicNotification(contentType = "application/json; charset=utf-8")
            givenTheIndexingHandlerApplies()
            every { storeOfAnyNotification() } returns StoreOutcome.STORED
            every { notificationProcessor.wakeUp() } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotificationBody)

                then("it is stored and acknowledged with 204") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) { storeOfAnyNotification() }
                }
            }
        }

        given("A notification that was received before") {
            givenAClassicNotification()
            givenTheIndexingHandlerApplies()
            every { storeOfAnyNotification() } returns StoreOutcome.ALREADY_RECEIVED

            `when`("Open Notificaties delivers it again") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotificationBody)

                then("it is acknowledged with 204, and the worker is not woken up because there is nothing new to handle") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A notification that failed for good") {
            givenAClassicNotification()
            givenTheIndexingHandlerApplies()
            every { storeOfAnyNotification() } returns StoreOutcome.SCHEDULED_AGAIN
            every { notificationProcessor.wakeUp() } just Runs

            `when`("Open Notificaties delivers it again") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotificationBody)

                then("it is acknowledged with 204, and the worker is woken up to handle it again") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A notification that cannot be stored, because the database fails") {
            givenAClassicNotification()
            givenTheIndexingHandlerApplies()
            every {
                storeOfAnyNotification()
            } throws IllegalStateException("fakeDatabaseFailure")

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotificationBody)

                then(
                    "it is answered with 500 and a problem without the exception message, so that Open Notificaties " +
                        "delivers it again"
                ) {
                    response.status shouldBe Response.Status.INTERNAL_SERVER_ERROR.statusCode
                    response.entity.toString() shouldContain "\"code\":\"error\""
                    response.entity.toString() shouldNotContain "fakeDatabaseFailure"
                    verify(exactly = 0) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A notification with a kenmerk that holds a name") {
            givenAClassicNotification()
            val besluittypeUrl = "https://example.com/catalogi/api/v1/besluittypen/${UUID.randomUUID()}"
            every { changeEventHandlers.applyingTo(any()) } returns emptyList()
            every {
                storeOfAnyNotificationWithoutHandlers()
            } returns StoreOutcome.STORED_WITHOUT_HANDLERS

            `when`("it is received") {
                val records = LogCapture(NotificationReceiver::class).use { logCapture ->
                    notificationReceiver.notificatieReceive(
                        httpHeaders,
                        """
                            {
                                "kanaal": "besluittypen",
                                "hoofdObject": "$besluittypeUrl",
                                "resource": "besluittype",
                                "resourceUrl": "$besluittypeUrl",
                                "actie": "update",
                                "aanmaakdatum": "2026-12-12T10:00:00Z",
                                "kenmerken": { "naam": "Jan Jansen" }
                            }
                        """.trimIndent()
                    )
                    logCapture.records
                }

                then(
                    "the notification is logged with its channel, resource URL, action and store outcome, and " +
                        "without its kenmerken"
                ) {
                    with(records.first { it.message == "Received notification" }) {
                        fields["channel"] shouldBe "BESLUITTYPEN"
                        fields["resourceUrl"] shouldBe besluittypeUrl
                        fields["action"] shouldBe "UPDATE"
                        fields["storeOutcome"] shouldBe "STORED_WITHOUT_HANDLERS"
                        containsAnywhere("naam") shouldBe false
                        containsAnywhere("Jan Jansen") shouldBe false
                    }
                }
            }
        }
    }

    context("Refusing a request") {
        given("A request without the authorization header") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns null

            `when`("a body is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "fakeNotJson")

                then("it is refused with 403 before the body is read, and nothing is stored") {
                    response.status shouldBe Response.Status.FORBIDDEN.statusCode
                    verify(exactly = 0) { storeOfAnyNotification() }
                }
            }
        }

        given("A request with a wrong authorization header") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns "fakeWrongSecret"

            `when`("a valid notification is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotificationBody)

                then("it is refused with 403 and nothing is stored") {
                    response.status shouldBe Response.Status.FORBIDDEN.statusCode
                    verify(exactly = 0) { storeOfAnyNotification() }
                }
            }
        }

        given("An authorized request with the content type text/plain") {
            givenAnAuthorizedJsonRequest(contentType = "text/plain")

            `when`("a valid notification is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotificationBody)

                then("it is refused with 415 and nothing is stored") {
                    response.status shouldBe Response.Status.UNSUPPORTED_MEDIA_TYPE.statusCode
                    verify(exactly = 0) { storeOfAnyNotification() }
                }
            }
        }

        given("An authorized request without a content type") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
            every { httpHeaders.getHeaderString(HttpHeaders.CONTENT_TYPE) } returns null

            `when`("a valid notification is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, zaakNotificationBody)

                then("it is refused with 415") {
                    response.status shouldBe Response.Status.UNSUPPORTED_MEDIA_TYPE.statusCode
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

        given("A body that is a JSON array instead of an object") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "[]")

                then("it is refused with 400 and the invalid param nonFieldErrors") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    response.entity.toString() shouldContain "\"name\":\"nonFieldErrors\""
                }
            }
        }

        given("An empty body") {
            givenAnAuthorizedJsonRequest()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, null)

                then("it is refused with 400 and the invalid param nonFieldErrors") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    response.entity.toString() shouldContain "\"name\":\"nonFieldErrors\""
                }
            }
        }

        given("A notification that is not valid") {
            givenAClassicNotification()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "{}")

                then("it is refused with 400, names the invalid fields, and nothing is stored") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    response.entity.toString() shouldContain "\"name\":\"kanaal\""
                    verify(exactly = 0) { storeOfAnyNotification() }
                }
            }
        }

        given("A body that is nested deeper than the JSON parser allows") {
            givenAnAuthorizedJsonRequest()
            val nestingDepth = 1001

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    "{\"kenmerken\":${"[".repeat(nestingDepth)}${"]".repeat(nestingDepth)}}"
                )

                then("it is refused with 400 and the code parse_error, as any other body that cannot be read as JSON") {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    response.entity.toString() shouldContain "\"code\":\"parse_error\""
                    response.entity.toString() shouldContain "\"name\":\"nonFieldErrors\""
                    response.entity.toString() shouldNotContain "nested"
                }
            }
        }

        given("A notification to which a handler applies, whose resourceUrl does not end in a UUID") {
            givenAClassicNotification()
            givenTheIndexingHandlerApplies()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    zaakNotificationBody.replace(
                        "\"resourceUrl\": \"$zaakUrl\"",
                        "\"resourceUrl\": \"https://example.com/zaken/api/v1/zaken/fakeNotUuid\""
                    )
                )

                then(
                    "it is refused with 400 and names resourceUrl, and nothing is stored, because a handler would fail " +
                        "to find the resource at every attempt"
                ) {
                    response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                    response.entity.toString() shouldContain "\"name\":\"resourceUrl\""
                    response.entity.toString() shouldNotContain "\"name\":\"hoofdObject\""
                    verify(exactly = 0) { storeOfAnyNotification() }
                }
            }
        }
    }

    context("Acknowledging a notification that ZAC does not handle") {
        given("A notification to which no handler applies, whose hoofdObject and resourceUrl do not end in a UUID") {
            givenAClassicNotification()
            every { changeEventHandlers.applyingTo(any()) } returns emptyList()
            every { storeOfAnyNotificationWithoutHandlers() } returns StoreOutcome.STORED_WITHOUT_HANDLERS

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    zaakNotificationBody.replace(zaakUrl.toString(), "https://example.com/fakeNotUuid")
                )

                then("it is acknowledged with 204, because no handler needs to find its resource") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) { storeOfAnyNotificationWithoutHandlers() }
                }
            }
        }

        given("A valid notification on a kanaal that ZAC does not know") {
            givenAClassicNotification()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    zaakNotificationBody.replace("\"kanaal\": \"zaken\"", "\"kanaal\": \"verzoeken\"")
                )

                then("it is acknowledged with 204 and not stored, so that Open Notificaties does not deliver it again") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { storeOfAnyNotification() }
                }
            }
        }

        given("A notification on the test kanaal, with which Open Notificaties checks an abonnement") {
            givenAClassicNotification()

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(
                    httpHeaders,
                    """
                        {
                            "kanaal": "test",
                            "hoofdObject": "https://example.com/test",
                            "resource": "test",
                            "resourceUrl": "https://example.com/test",
                            "actie": "test",
                            "aanmaakdatum": "2026-12-12T10:00:00Z"
                        }
                    """.trimIndent()
                )

                then("it is acknowledged with 204 and not stored") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { storeOfAnyNotification() }
                }
            }
        }
    }

    context("Receiving a CloudEvent") {
        val cloudEventIdentity = DeliveryIdentity("fakeSource", "fakeEventId", NotificationForm.CLOUDEVENT)
        val cloudEventChangeEvent = zaakNotification.toChangeEvent()
        val cloudEvent = NotificationReadResult.Valid(cloudEventIdentity, cloudEventChangeEvent, "fakeChangeKey")

        given("A CloudEvent in structured mode") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
            every {
                httpHeaders.getHeaderString(HttpHeaders.CONTENT_TYPE)
            } returns "application/cloudevents+json; charset=utf-8"
            every { cloudEventReader.readStructured(any()) } returns cloudEvent
            givenTheIndexingHandlerApplies()
            every {
                receivedNotificationRepository.store(
                    identity = cloudEventIdentity,
                    changeEvent = cloudEventChangeEvent,
                    changeKey = "fakeChangeKey",
                    handlers = listOf(ChangeEventHandlerName.INDEXING)
                )
            } returns StoreOutcome.STORED
            every { notificationProcessor.wakeUp() } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "{}")

                then("it is stored with the identity and change key that the CloudEvent reader gives") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) {
                        receivedNotificationRepository.store(
                            identity = cloudEventIdentity,
                            changeEvent = cloudEventChangeEvent,
                            changeKey = "fakeChangeKey",
                            handlers = listOf(ChangeEventHandlerName.INDEXING)
                        )
                        notificationProcessor.wakeUp()
                    }
                }
            }
        }

        given("A CloudEvent in binary mode, with its attributes in ce- headers and its data as the JSON body") {
            givenAnAuthorizedJsonRequest()
            every { cloudEventReader.isBinary(httpHeaders) } returns true
            every { cloudEventReader.readBinary(httpHeaders, any()) } returns cloudEvent
            givenTheIndexingHandlerApplies()
            every { storeOfAnyNotification() } returns StoreOutcome.STORED
            every { notificationProcessor.wakeUp() } just Runs

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "{}")

                then("it is read as a CloudEvent and stored") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 1) {
                        receivedNotificationRepository.store(
                            identity = cloudEventIdentity,
                            changeEvent = cloudEventChangeEvent,
                            changeKey = "fakeChangeKey",
                            handlers = any()
                        )
                    }
                }
            }
        }

        given("A CloudEvent that is the twin of a notification that ZAC received in the other form") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
            every { httpHeaders.getHeaderString(HttpHeaders.CONTENT_TYPE) } returns "application/cloudevents+json"
            every { cloudEventReader.readStructured(any()) } returns cloudEvent
            givenTheIndexingHandlerApplies()
            every { storeOfAnyNotification() } returns StoreOutcome.TWIN

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "{}")

                then("it is acknowledged with 204, and the worker is not woken up because a twin is not handled") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { notificationProcessor.wakeUp() }
                }
            }
        }

        given("A CloudEvent that ZAC does not handle") {
            every { httpHeaders.getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
            every { httpHeaders.getHeaderString(HttpHeaders.CONTENT_TYPE) } returns "application/cloudevents+json"
            every { cloudEventReader.readStructured(any()) } returns NotificationReadResult.NotHandled

            `when`("it is received") {
                val response = notificationReceiver.notificatieReceive(httpHeaders, "{}")

                then("it is acknowledged with 204 and not stored, so that Open Notificaties does not deliver it again") {
                    response.status shouldBe Response.Status.NO_CONTENT.statusCode
                    verify(exactly = 0) { storeOfAnyNotification() }
                }
            }
        }
    }
})
