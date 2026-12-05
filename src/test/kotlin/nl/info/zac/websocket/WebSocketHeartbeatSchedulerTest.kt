/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import jakarta.websocket.CloseReason
import jakarta.websocket.RemoteEndpoint
import jakarta.websocket.SendHandler
import jakarta.websocket.SendResult
import jakarta.websocket.Session
import nl.info.zac.log.LogCapture
import nl.info.zac.websocket.log.WebSocketHeartbeatSchedulerStarted
import java.io.IOException

class WebSocketHeartbeatSchedulerTest : BehaviorSpec({
    val screenEventConnectionRegistry = mockk<ScreenEventConnectionRegistry>()
    val webSocketHeartbeatScheduler = WebSocketHeartbeatScheduler(screenEventConnectionRegistry)

    afterEach {
        checkUnnecessaryStub()
    }

    given("an application that starts") {
        `when`("the scheduler observes the start of the application scope") {
            val records = LogCapture(WebSocketHeartbeatScheduler::class).use { logCapture ->
                webSocketHeartbeatScheduler.onStartup(Any())
                logCapture.records
            }

            then("the starting of the scheduler is logged") {
                records.single().message shouldBe
                    WebSocketHeartbeatSchedulerStarted.description
            }
        }
    }

    given("an open WebSocket session") {
        val session = mockk<Session>()
        val asyncRemote = mockk<RemoteEndpoint.Async>(relaxed = true)
        every { screenEventConnectionRegistry.listSessions() } returns setOf(session)
        every { session.isOpen } returns true
        every { session.asyncRemote } returns asyncRemote

        `when`("heartbeats are sent") {
            webSocketHeartbeatScheduler.sendHeartbeats()

            then(
                "the heartbeat text frame is sent without waiting for the client, " +
                    "so that the client can tell a dead connection from a quiet one"
            ) {
                verify(exactly = 1) { asyncRemote.sendText("""{"heartbeat":true}""", any<SendHandler>()) }
            }
        }
    }

    given("a closed WebSocket session") {
        val session = mockk<Session>()
        every { screenEventConnectionRegistry.listSessions() } returns setOf(session)
        every { session.isOpen } returns false

        `when`("heartbeats are sent") {
            webSocketHeartbeatScheduler.sendHeartbeats()

            then("no heartbeat is sent to the session") {
                verify(exactly = 0) { session.asyncRemote }
            }
        }
    }

    given("a session whose heartbeat was delivered") {
        val scheduler = WebSocketHeartbeatScheduler(screenEventConnectionRegistry)
        val session = mockk<Session>(relaxed = true)
        val sendHandler = slot<SendHandler>()
        every { screenEventConnectionRegistry.listSessions() } returns setOf(session)
        every { session.isOpen } returns true
        every { session.asyncRemote.sendText(any(), capture(sendHandler)) } answers {
            sendHandler.captured.onResult(SendResult())
        }

        `when`("heartbeats are sent twice") {
            scheduler.sendHeartbeats()
            scheduler.sendHeartbeats()

            then("the session gets both heartbeats and stays open") {
                verify(exactly = 2) { session.asyncRemote.sendText(any(), any<SendHandler>()) }
                verify(exactly = 0) { session.close(any()) }
            }
        }
    }

    given("a client that stops reading, alongside a client that reads") {
        val scheduler = WebSocketHeartbeatScheduler(screenEventConnectionRegistry)
        val slowSession = mockk<Session>(relaxed = true)
        val healthySession = mockk<Session>(relaxed = true)
        val healthySendHandler = slot<SendHandler>()
        every { screenEventConnectionRegistry.listSessions() } returns setOf(slowSession, healthySession)
        every { slowSession.isOpen } returns true
        every { slowSession.id } returns "fakeSlowSessionId"
        every { healthySession.isOpen } returns true
        every { healthySession.asyncRemote.sendText(any(), capture(healthySendHandler)) } answers {
            healthySendHandler.captured.onResult(SendResult())
        }

        `when`("the next heartbeat is due while the previous one to the slow client is still not delivered") {
            val records = LogCapture(WebSocketHeartbeatScheduler::class).use { logCapture ->
                scheduler.sendHeartbeats()
                scheduler.sendHeartbeats()
                logCapture.records
            }

            then("the slow connection is closed, so that its client reconnects and refetches") {
                verify(exactly = 1) {
                    slowSession.close(match { it.closeCode.code == CloseReason.CloseCodes.UNEXPECTED_CONDITION.code })
                }
                verify(exactly = 1) { slowSession.asyncRemote.sendText(any(), any<SendHandler>()) }
            }

            then("the client that reads keeps receiving its heartbeats") {
                verify(exactly = 2) { healthySession.asyncRemote.sendText(any(), any<SendHandler>()) }
                verify(exactly = 0) { healthySession.close(any()) }
            }

            then("the closing is logged with the session id") {
                with(records.single()) {
                    message shouldBe "WebSocket send failed, connection closed"
                    fields["sessionId"] shouldBe "fakeSlowSessionId"
                    fields["reason"] shouldBe "previous heartbeat not delivered"
                }
            }
        }
    }

    given("a session whose heartbeat fails") {
        val session = mockk<Session>(relaxed = true)
        val sendHandler = slot<SendHandler>()
        every { screenEventConnectionRegistry.listSessions() } returns setOf(session)
        every { session.isOpen } returns true
        every { session.asyncRemote.sendText(any(), capture(sendHandler)) } answers {
            sendHandler.captured.onResult(SendResult(IOException("connection reset")))
        }

        `when`("heartbeats are sent") {
            webSocketHeartbeatScheduler.sendHeartbeats()

            then("the connection is closed as an unexpected condition") {
                verify(exactly = 1) {
                    session.close(match { it.closeCode.code == CloseReason.CloseCodes.UNEXPECTED_CONDITION.code })
                }
            }
        }
    }
})
