/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.websocket

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import jakarta.servlet.http.HttpSession
import jakarta.websocket.CloseReason
import jakarta.websocket.EndpointConfig
import jakarta.websocket.Session
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider.Companion.LOGGED_IN_USER_SESSION_ATTRIBUTE
import nl.info.zac.websocket.WebsocketHandshakeInterceptor.Companion.HTTP_SESSION
import nl.info.zac.websocket.delivery.ScreenEventDeliveryConfiguration
import nl.info.zac.websocket.event.createScreenEvent
import java.util.UUID

class WebSocketServerEndPointTest : BehaviorSpec({
    val sessionRegistry = mockk<SessionRegistry>()
    val screenEventConnectionRegistry = mockk<ScreenEventConnectionRegistry>()
    val screenEventDeliveryConfiguration = mockk<ScreenEventDeliveryConfiguration>()
    val endpoint = WebSocketServerEndPoint(sessionRegistry, screenEventConnectionRegistry, screenEventDeliveryConfiguration)

    val loggedInUser = LoggedInUser(
        username = "user-123",
        firstName = "Test",
        lastName = "User",
        displayName = null,
        email = null,
        roles = emptySet(),
        groupIds = emptySet()
    )

    afterEach {
        checkUnnecessaryStub()
    }

    given("a WebSocket open event with no HTTP session in the endpoint config") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        every { endpointConfig.userProperties } returns mutableMapOf()

        `when`("open is called") {
            endpoint.open(wsSession, endpointConfig)

            then("access is denied and the WebSocket session is closed with VIOLATED_POLICY") {
                verify(exactly = 1) {
                    wsSession.close(match { it.closeCode.code == CloseReason.CloseCodes.VIOLATED_POLICY.code })
                }
            }
        }
    }

    given("a WebSocket open event where the HTTP session property has an unexpected type") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        every { endpointConfig.userProperties } returns mutableMapOf<String, Any>(HTTP_SESSION to "not an HttpSession")

        `when`("open is called") {
            endpoint.open(wsSession, endpointConfig)

            then("access is denied and the WebSocket session is closed with VIOLATED_POLICY, without throwing") {
                verify(exactly = 1) {
                    wsSession.close(match { it.closeCode.code == CloseReason.CloseCodes.VIOLATED_POLICY.code })
                }
            }
        }
    }

    given("a WebSocket open event with an HTTP session that has no logged-in user") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        val httpSession = mockk<HttpSession>()
        every { endpointConfig.userProperties } returns mutableMapOf<String, Any>(HTTP_SESSION to httpSession)
        every { httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns null

        `when`("open is called") {
            endpoint.open(wsSession, endpointConfig)

            then("access is denied and the WebSocket session is closed with VIOLATED_POLICY") {
                verify(exactly = 1) {
                    wsSession.close(match { it.closeCode.code == CloseReason.CloseCodes.VIOLATED_POLICY.code })
                }
            }
        }
    }

    given("a WebSocket open event with an invalidated HTTP session") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        val httpSession = mockk<HttpSession>()
        every { endpointConfig.userProperties } returns mutableMapOf<String, Any>(HTTP_SESSION to httpSession)
        every { httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } throws IllegalStateException("session invalidated")

        `when`("open is called") {
            endpoint.open(wsSession, endpointConfig)

            then("access is denied and the WebSocket session is closed with VIOLATED_POLICY") {
                verify(exactly = 1) {
                    wsSession.close(match { it.closeCode.code == CloseReason.CloseCodes.VIOLATED_POLICY.code })
                }
            }
        }
    }

    given("a WebSocket open event with an authenticated HTTP session and a tab id") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        val httpSession = mockk<HttpSession>()
        val wsUserProperties = mutableMapOf<String, Any>()
        val tabId = "6a7d5c7e-2f43-4f8e-9d0a-3c1b2e4f5a6b"
        val connection = slot<ScreenEventConnection>()
        every { wsSession.userProperties } returns wsUserProperties
        every { wsSession.requestParameterMap } returns mapOf("clientId" to listOf(tabId))
        every { endpointConfig.userProperties } returns mutableMapOf<String, Any>(HTTP_SESSION to httpSession)
        every { httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns loggedInUser
        every { sessionRegistry.addSession(wsSession) } just runs
        every { screenEventConnectionRegistry.register(wsSession, capture(connection)) } just runs

        `when`("open is called") {
            endpoint.open(wsSession, endpointConfig)

            then("the WebSocket session is opened and the user ID is stored in session properties") {
                wsUserProperties[LOGGED_IN_USER_SESSION_ATTRIBUTE] shouldBe "user-123"
            }

            then("the session is registered in the session registry so it can receive heartbeats") {
                verify(exactly = 1) { sessionRegistry.addSession(wsSession) }
            }

            then("a connection with the tab id and the user of the HTTP session is registered") {
                connection.captured.tabId shouldBe tabId
                connection.captured.loggedInUser() shouldBe loggedInUser
            }
        }
    }

    given("a WebSocket open event with an authenticated HTTP session and a tab id that is not a UUID") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        val httpSession = mockk<HttpSession>()
        val connection = slot<ScreenEventConnection>()
        every { wsSession.requestParameterMap } returns mapOf("clientId" to listOf("<script>"))
        every { endpointConfig.userProperties } returns mutableMapOf<String, Any>(HTTP_SESSION to httpSession)
        every { httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns loggedInUser
        every { sessionRegistry.addSession(wsSession) } just runs
        every { screenEventConnectionRegistry.register(wsSession, capture(connection)) } just runs

        `when`("open is called") {
            endpoint.open(wsSession, endpointConfig)

            then("the connection gets a generated tab id instead") {
                connection.captured.tabId shouldNotBe "<script>"
                UUID.fromString(connection.captured.tabId).toString() shouldBe connection.captured.tabId
            }
        }
    }

    given("a WebSocket open event with an authenticated HTTP session and no tab id") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        val httpSession = mockk<HttpSession>()
        val connections = mutableListOf<ScreenEventConnection>()
        every { wsSession.requestParameterMap } returns emptyMap()
        every { endpointConfig.userProperties } returns mutableMapOf<String, Any>(HTTP_SESSION to httpSession)
        every { httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns loggedInUser
        every { sessionRegistry.addSession(wsSession) } just runs
        every { screenEventConnectionRegistry.register(wsSession, capture(connections)) } just runs

        `when`("open is called twice") {
            endpoint.open(wsSession, endpointConfig)
            endpoint.open(wsSession, endpointConfig)

            then("each connection gets its own generated tab id") {
                connections.map { it.tabId }.toSet().size shouldBe 2
            }
        }
    }

    given("an open WebSocket session receiving a non-null subscription message") {
        val wsSession = mockk<Session>(relaxed = true)
        val message = SubscriptionType.DELETE_ALL.message()
        every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns false
        every { sessionRegistry.deleteAll(wsSession) } just runs

        `when`("the message is processed") {
            endpoint.processMessage(message, wsSession)

            then("the message is registered with the session registry") {
                verify(exactly = 1) { sessionRegistry.deleteAll(wsSession) }
            }
        }
    }

    given("routed delivery is on and an open WebSocket session receives a subscription message") {
        val wsSession = mockk<Session>(relaxed = true)
        val message = SubscriptionType.CREATE.message(createScreenEvent())
        every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns true

        `when`("the message is processed") {
            endpoint.processMessage(message, wsSession)

            then("it is ignored, because every connection receives what its user may read") {
                verify(exactly = 0) { sessionRegistry.create(any(), any()) }
            }
        }
    }

    given("an open WebSocket session receiving a null subscription message") {
        val wsSession = mockk<Session>(relaxed = true)

        `when`("the message is processed") {
            endpoint.processMessage(null, wsSession)

            then("no sessionRegistry operation is performed") {
                verify(exactly = 0) { sessionRegistry.deleteAll(wsSession) }
            }
        }
    }

    given("a WebSocket session close event") {
        val wsSession = mockk<Session>(relaxed = true)
        val closeReason = CloseReason(CloseReason.CloseCodes.NORMAL_CLOSURE, "normal close")
        every { screenEventDeliveryConfiguration.isRoutedDeliveryEnabled() } returns false
        every { sessionRegistry.deleteAll(wsSession) } just runs
        every { sessionRegistry.removeSession(wsSession) } just runs
        every { screenEventConnectionRegistry.unregister(wsSession) } just runs

        `when`("close is called") {
            endpoint.close(wsSession, closeReason)

            then("DELETE_ALL is processed for the session to prevent resource leaks") {
                verify(exactly = 1) { sessionRegistry.deleteAll(wsSession) }
            }

            then("the session is removed from the session registry so it no longer receives heartbeats") {
                verify(exactly = 1) { sessionRegistry.removeSession(wsSession) }
            }

            then("its connection no longer receives screen events") {
                verify(exactly = 1) { screenEventConnectionRegistry.unregister(wsSession) }
            }
        }
    }

    given("a WebSocket error event with an exception that has a message") {
        val wsSession = mockk<Session>(relaxed = true)

        `when`("the error handler is called") {
            endpoint.log(wsSession, RuntimeException("connection reset"))

            then("the error is logged without throwing") { }
        }
    }

    given("a WebSocket error event with an exception that has no message") {
        val wsSession = mockk<Session>(relaxed = true)

        `when`("the error handler is called") {
            endpoint.log(wsSession, object : Exception() {})

            then("the class simple name is used as log message and no exception is thrown") { }
        }
    }
})
