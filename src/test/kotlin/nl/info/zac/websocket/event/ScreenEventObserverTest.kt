/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.event

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import jakarta.websocket.RemoteEndpoint
import jakarta.websocket.Session
import nl.info.zac.event.Opcode
import nl.info.zac.log.LogCapture
import nl.info.zac.websocket.SessionRegistry
import nl.info.zac.websocket.log.ScreenEventJsonConversionFailed
import java.util.logging.Level
import nl.info.zac.websocket.delivery.RoutedScreenEventDelivery
import nl.info.zac.websocket.delivery.ScreenEventDeliveryConfiguration

class ScreenEventObserverTest : BehaviorSpec({
    val sessionRegistry = mockk<SessionRegistry>()
    val screenEventDeliveryConfiguration = mockk<ScreenEventDeliveryConfiguration>()
    val routedScreenEventDelivery = mockk<RoutedScreenEventDelivery>()
    val screenEventObserver = ScreenEventObserver(sessionRegistry, screenEventDeliveryConfiguration, routedScreenEventDelivery)
    val objectMapper = ObjectMapper()


    afterEach {
        checkUnnecessaryStub()
    }

    context("Handling a screen event") {
        given("a screen event to which a session has subscribed") {
            every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns false
            val screenEvent = createScreenEvent(
                opcode = Opcode.UPDATED,
                screenEventType = ScreenEventType.ZAAK,
                screenEventId = createScreenEventId(resource = "fakeResource", detail = "fakeDetail")
            ).apply { actorUsername = "fakeUsername" }
            val session = mockk<Session>()
            val asyncRemoteEndpoint = mockk<RemoteEndpoint.Async>()
            val jsonSlot = slot<String>()
            every { sessionRegistry.listSessions(screenEvent) } returns setOf(session)
            every { session.asyncRemote } returns asyncRemoteEndpoint
            every { asyncRemoteEndpoint.sendText(capture(jsonSlot)) } returns mockk()

            `when`("the event is fired") {
                screenEventObserver.onFire(screenEvent)

                then("the event is sent to the session as JSON") {
                    verify(exactly = 1) { asyncRemoteEndpoint.sendText(any()) }
                    objectMapper.readTree(jsonSlot.captured) shouldBe objectMapper.readTree(
                        """
                        {
                            "timestamp": ${screenEvent.timestamp},
                            "opcode": "UPDATED",
                            "objectType": "ZAAK",
                            "objectId": { "resource": "fakeResource", "detail": "fakeDetail" },
                            "actorUsername": "fakeUsername"
                        }
                        """.trimIndent()
                    )
                }
            }
        }

        given("a screen event to which no session has subscribed") {
            every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns false
            val screenEvent = createScreenEvent()
            every { sessionRegistry.listSessions(screenEvent) } returns emptySet()

            `when`("the event is fired") {
                screenEventObserver.onFire(screenEvent)

                then("nothing is sent") {
                    verify(exactly = 1) { sessionRegistry.listSessions(screenEvent) }
                }
            }
        }

        given("a screen event for which listing the subscribed sessions fails") {
            every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns false
            val screenEvent = createScreenEvent(screenEventType = ScreenEventType.TAAK)
            every { sessionRegistry.listSessions(screenEvent) } throws IllegalStateException("fakeMessage")

            `when`("the event is fired") {
                screenEventObserver.onFire(screenEvent)

                then("the failure is logged and not thrown, because nobody awaits the asynchronous event") {
                    verify(exactly = 1) { sessionRegistry.listSessions(screenEvent) }
                }
            }
        }

        given("a screen event for the signaleringen of an employee, whose object ID is the username") {
            val screenEvent = createScreenEvent(
                opcode = Opcode.UPDATED,
                screenEventType = ScreenEventType.SIGNALERINGEN,
                screenEventId = createScreenEventId(resource = "fakeSignaleringenUsername")
        )
            every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns false
            every { sessionRegistry.listSessions(screenEvent) } returns emptySet()

            `when`("the event is fired") {
                val records = LogCapture(ScreenEventObserver::class).use { logCapture ->
                    screenEventObserver.onFire(screenEvent)
                    logCapture.records
                }

                then("the event is logged with its opcode and type, but not with the username in its ID") {
                    with(records.single()) {
                        message shouldBe "Received screen event"
                        mdc["opcode"] shouldBe "UPDATED"
                        mdc["screenEventType"] shouldBe "SIGNALERINGEN"
                        containsAnywhere("fakeSignaleringenUsername") shouldBe false
                    }
                }
            }
        }

        given("a screen event that cannot be converted to JSON") {
            val screenEvent = createScreenEvent(screenEventType = ScreenEventType.ZAAK)
            val jsonProcessingException = object : JsonProcessingException("fakeJsonMessage") {}
            every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns false
            every { sessionRegistry.listSessions(screenEvent) } throws jsonProcessingException

            `when`("the event is fired") {
                val records = LogCapture(ScreenEventObserver::class).use { logCapture ->
                    screenEventObserver.onFire(screenEvent)
                    logCapture.records
                }

                then("a warning with the exception is logged and nothing is thrown") {
                    with(records.single { it.level == Level.WARNING }) {
                        message shouldBe ScreenEventJsonConversionFailed.description
                        thrown shouldBe jsonProcessingException
                    }
                }
            }
        }
    }

    context("Handling a screen event with routed delivery on") {
        given("a screen event") {
            val screenEvent = createScreenEvent()
            every { routedScreenEventDelivery.deliver(screenEvent) } just runs
            every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns true

            `when`("the event is fired") {
                screenEventObserver.onFire(screenEvent)

                then("it is delivered by audience and the subscriptions are not consulted") {
                    verify(exactly = 1) { routedScreenEventDelivery.deliver(screenEvent) }
                    verify(exactly = 0) { sessionRegistry.listSessions(any()) }
                }
            }
        }
    }
})
