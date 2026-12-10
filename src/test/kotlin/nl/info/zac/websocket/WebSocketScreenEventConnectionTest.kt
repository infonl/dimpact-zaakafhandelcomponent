/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.servlet.http.HttpSession
import jakarta.websocket.CloseReason
import jakarta.websocket.SendHandler
import jakarta.websocket.SendResult
import jakarta.websocket.Session
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider.Companion.LOGGED_IN_USER_SESSION_ATTRIBUTE
import nl.info.zac.log.LogCapture
import java.io.IOException

class WebSocketScreenEventConnectionTest : BehaviorSpec({
    val tabId = "6a7d5c7e-2f43-4f8e-9d0a-3c1b2e4f5a6b"

    given("a connection whose HTTP session has a logged-in user") {
        val httpSession = mockk<HttpSession>()
        val firstUser = mockk<LoggedInUser>()
        val secondUser = mockk<LoggedInUser>()
        every { httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } returnsMany listOf(firstUser, secondUser)
        val connection = WebSocketScreenEventConnection(mockk<Session>(), httpSession, tabId)

        `when`("the user is read twice while the session changes in between") {
            val users = listOf(connection.loggedInUser(), connection.loggedInUser())

            then("each read returns the user of the HTTP session at that moment") {
                users shouldBe listOf(firstUser, secondUser)
            }
        }
    }

    given("a connection whose HTTP session was invalidated") {
        val httpSession = mockk<HttpSession>()
        every { httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } throws IllegalStateException("invalidated")
        val connection = WebSocketScreenEventConnection(mockk<Session>(), httpSession, tabId)

        `when`("the user is read") {
            val loggedInUser = connection.loggedInUser()

            then("there is no user") {
                loggedInUser.shouldBeNull()
            }
        }
    }

    given("a connection") {
        val session = mockk<Session>(relaxed = true)
        val connection = WebSocketScreenEventConnection(session, mockk<HttpSession>(), tabId)

        `when`("a message is sent") {
            connection.send("{}")

            then("it is sent asynchronously on the WebSocket session") {
                verify(exactly = 1) { session.asyncRemote.sendText("{}", any<SendHandler>()) }
            }
        }
    }

    given("a connection whose client cannot be sent screen events") {
        val session = mockk<Session>(relaxed = true)
        val sendHandlers = mutableListOf<SendHandler>()
        every { session.isOpen } returns true
        every { session.id } returns "fakeFailingSessionId"
        every { session.asyncRemote.sendText(any(), capture(sendHandlers)) } answers {
            sendHandlers.last().onResult(SendResult(IOException("broken pipe")))
        }
        val connection = WebSocketScreenEventConnection(session, mockk<HttpSession>(), tabId)

        `when`("two events fail to send") {
            val records = LogCapture(WebSocketScreenEventConnection::class).use { logCapture ->
                connection.send("{}")
                connection.send("{}")
                logCapture.records
            }

            then(
                "the connection is closed once as an unexpected condition, " +
                    "so that the client reconnects and refetches what it missed"
            ) {
                verify(exactly = 1) {
                    session.close(match { it.closeCode.code == CloseReason.CloseCodes.UNEXPECTED_CONDITION.code })
                }
            }

            then("the failure is logged once with the session id") {
                with(records.single()) {
                    message shouldBe "WebSocket send failed, connection closed"
                    fields["sessionId"] shouldBe "fakeFailingSessionId"
                }
            }
        }
    }
})
