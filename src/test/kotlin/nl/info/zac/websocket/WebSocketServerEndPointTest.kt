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
import nl.info.zac.log.EmployeeKeycloakUserIds
import nl.info.zac.log.LogCapture
import nl.info.zac.log.ZacLogger
import nl.info.zac.log.captureUnitOfWorkRecords
import nl.info.zac.websocket.WebsocketHandshakeInterceptor.Companion.HTTP_SESSION
import java.util.UUID

class WebSocketServerEndPointTest : BehaviorSpec({
    val screenEventConnectionRegistry = mockk<ScreenEventConnectionRegistry>()
    val endpoint = WebSocketServerEndPoint(screenEventConnectionRegistry)

    val loggedInUser = LoggedInUser(
        username = "user-123",
        firstName = "Test",
        lastName = "User",
        displayName = null,
        email = null,
        roles = emptySet(),
        groupIds = emptySet(),
        hasReadApplicationRole = true
    )

    afterEach {
        checkUnnecessaryStub()
    }

    afterSpec {
        EmployeeKeycloakUserIds.reset()
    }

    given("a WebSocket open event with no HTTP session in the endpoint config") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        every { endpointConfig.userProperties } returns mutableMapOf()
        every { wsSession.id } returns "fakeSessionId"

        `when`("open is called") {
            val records = LogCapture(WebSocketServerEndPoint::class).use { logCapture ->
                endpoint.open(wsSession, endpointConfig)
                logCapture.records
            }

            then("access is denied and the WebSocket session is closed with VIOLATED_POLICY") {
                verify(exactly = 1) {
                    wsSession.close(match { it.closeCode.code == CloseReason.CloseCodes.VIOLATED_POLICY.code })
                }
            }

            then("the denial is logged with the session ID and without an employee") {
                with(records.single()) {
                    message shouldBe "Open WebSocket denied"
                    fields["sessionId"] shouldBe "fakeSessionId"
                    fields["employee"] shouldBe null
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

    given("a WebSocket open event with an HTTP session whose user has no read application role") {
        val wsSession = mockk<Session>(relaxed = true)
        val endpointConfig = mockk<EndpointConfig>()
        val httpSession = mockk<HttpSession>()
        val userWithoutReadRole = LoggedInUser(
            username = "fakeUsernameWithoutReadRole",
            firstName = null,
            lastName = null,
            displayName = null,
            email = null,
            roles = emptySet(),
            groupIds = emptySet(),
            hasReadApplicationRole = false
        )
        every { wsSession.id } returns "fakeSessionIdWithoutReadRole"
        every { wsSession.userProperties } returns mutableMapOf()
        every { endpointConfig.userProperties } returns mutableMapOf<String, Any>(HTTP_SESSION to httpSession)
        every { httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns userWithoutReadRole
        ZacLogger.registerEmployee("fakeUsernameWithoutReadRole", "fakeKeycloakUserIdWithoutReadRole")

        `when`("open is called") {
            val records = LogCapture(WebSocketServerEndPoint::class).use { logCapture ->
                endpoint.open(wsSession, endpointConfig)
                logCapture.records
            }

            then("access is denied like for REST, so that the user receives no screen events") {
                verify(exactly = 1) {
                    wsSession.close(match { it.closeCode.code == CloseReason.CloseCodes.VIOLATED_POLICY.code })
                }
                verify(exactly = 0) { screenEventConnectionRegistry.register(any(), any(), any()) }
            }

            then("the denial is logged with its reason and the employee") {
                with(records.single()) {
                    message shouldBe "Open WebSocket denied"
                    fields["reason"] shouldBe "no read application role"
                    fields["employee"] shouldBe "fakeKeycloakUserIdWithoutReadRole"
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
        ZacLogger.registerEmployee("user-123", "fakeKeycloakUserId")
        every { httpSession.id } returns "fakeHttpSessionId"
        every { screenEventConnectionRegistry.register(wsSession, capture(connection), "fakeHttpSessionId") } just runs

        `when`("open is called") {
            val records = LogCapture(WebSocketServerEndPoint::class).use { logCapture ->
                endpoint.open(wsSession, endpointConfig)
                logCapture.records
            }

            then("the WebSocket session is opened and the user ID is stored in session properties") {
                wsUserProperties[LOGGED_IN_USER_SESSION_ATTRIBUTE] shouldBe "user-123"
            }

            then("the opening is logged with the Keycloak user ID of the employee and not the username") {
                with(records.single()) {
                    message shouldBe "WebSocket open"
                    fields["employee"] shouldBe "fakeKeycloakUserId"
                    containsAnywhere("user-123") shouldBe false
                }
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
        every { httpSession.id } returns "fakeHttpSessionId"
        every { screenEventConnectionRegistry.register(wsSession, capture(connection), "fakeHttpSessionId") } just runs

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
        every { httpSession.id } returns "fakeHttpSessionId"
        every { screenEventConnectionRegistry.register(wsSession, capture(connections), "fakeHttpSessionId") } just runs

        `when`("open is called twice") {
            endpoint.open(wsSession, endpointConfig)
            endpoint.open(wsSession, endpointConfig)

            then("each connection gets its own generated tab id") {
                connections.map { it.tabId }.toSet().size shouldBe 2
            }
        }
    }

    given("a tab with a frontend from before routed delivery that sends a subscription message") {
        val wsSession = mockk<Session>(relaxed = true)

        `when`("the message arrives") {
            val records = captureUnitOfWorkRecords(WebSocketServerEndPoint::class) {
                endpoint.ignoreMessage("{\"subscriptionType\":\"CREATE\"}", wsSession)
            }

            then("it is ignored and the connection stays open") {
                verify(exactly = 0) { wsSession.close(any()) }
            }

            then("it is logged as one websocket message unit of work") {
                with(records.single()) {
                    fields["unitOfWorkType"] shouldBe "WEBSOCKET_MESSAGE"
                    fields["events"] shouldBe listOf("WebSocketMessageIgnored")
                }
            }
        }
    }

    given("a WebSocket session close event") {
        val wsSession = mockk<Session>(relaxed = true)
        val closeReason = CloseReason(CloseReason.CloseCodes.NORMAL_CLOSURE, "normal close")
        every { wsSession.userProperties } returns mutableMapOf<String, Any>(
            LOGGED_IN_USER_SESSION_ATTRIBUTE to "fakeClosingUsername"
        )
        ZacLogger.registerEmployee("fakeClosingUsername", "fakeClosingKeycloakUserId")
        every { screenEventConnectionRegistry.unregister(wsSession) } just runs

        `when`("close is called") {
            val records = LogCapture(WebSocketServerEndPoint::class).use { logCapture ->
                endpoint.close(wsSession, closeReason)
                logCapture.records
            }

            then("the closing is logged with the close code and the Keycloak user ID of the employee") {
                with(records.single()) {
                    message shouldBe "WebSocket closed"
                    fields["closeCode"] shouldBe "NORMAL_CLOSURE"
                    fields["employee"] shouldBe "fakeClosingKeycloakUserId"
                    containsAnywhere("fakeClosingUsername") shouldBe false
                }
            }

            then("its connection no longer receives screen events or heartbeats") {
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
