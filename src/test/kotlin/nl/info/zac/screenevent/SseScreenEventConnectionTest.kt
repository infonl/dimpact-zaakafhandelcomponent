/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import jakarta.servlet.http.HttpSession
import nl.info.zac.authentication.LoggedInUserProvider.Companion.LOGGED_IN_USER_SESSION_ATTRIBUTE
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.log.Employee
import nl.info.zac.log.LogCapture
import nl.info.zac.screenevent.SseScreenEventConnection.CloseReason
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.logging.Level

class SseScreenEventConnectionTest : BehaviorSpec({
    given("an open stream whose user changes in the HTTP session") {
        val firstUser = createLoggedInUser(username = "fakeFirstUsername")
        val secondUser = createLoggedInUser(username = "fakeSecondUsername")
        val httpSession = mockk<HttpSession> {
            every { getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } returnsMany listOf(firstUser, secondUser)
        }
        val stream = SseScreenEventConnectionFixture(httpSession) { CompletableFuture.completedFuture(null) }

        `when`("the user is read twice while the session changes in between") {
            val users = listOf(stream.connection.loggedInUser(), stream.connection.loggedInUser())

            then("each read returns the user of the HTTP session at that moment, so a change in rollen applies") {
                users shouldBe listOf(firstUser, secondUser)
            }
        }
    }

    given("an open stream whose sends are delivered") {
        val stream = SseScreenEventConnectionFixture { CompletableFuture.completedFuture(null) }

        `when`("a screen event is sent") {
            stream.connection.send("""{"objectType":"ZAAK"}""")

            then("it is sent as an unnamed event with the screen event as data") {
                stream.sent shouldContainExactly listOf("""message:{"objectType":"ZAAK"}""")
                stream.connection.isOpen shouldBe true
            }
        }

        `when`("two heartbeats are sent") {
            stream.sink.sent.clear()
            stream.connection.sendHeartbeat()
            stream.connection.sendHeartbeat()

            then("both are sent and the stream stays open") {
                stream.sent shouldContainExactly listOf("heartbeat:1", "heartbeat:1")
                stream.connection.isOpen shouldBe true
            }
        }
    }

    given("an open stream whose sends never complete, because the client stopped reading") {
        val stream = SseScreenEventConnectionFixture { CompletableFuture<Void>() }

        `when`("a heartbeat is sent while the previous one is still not delivered") {
            stream.connection.sendHeartbeat()
            stream.connection.sendHeartbeat()

            then("the stream is closed, so that the client reconnects and reads everything again") {
                stream.sent shouldContainExactly listOf("heartbeat:1")
                stream.isSinkClosed shouldBe true
                stream.closedConnections shouldContainExactly listOf(stream.connection)
            }
        }
    }

    given("an open stream whose client disconnected, so that a send fails with a broken pipe") {
        val stream = SseScreenEventConnectionFixture {
            CompletableFuture.failedFuture<Void>(CompletionException(IOException("fakeBrokenPipe")))
        }

        `when`("a screen event is sent") {
            val records = LogCapture(SseScreenEventConnection::class).use { logCapture ->
                stream.connection.send("{}")
                logCapture.records
            }

            then("the stream is closed once and no longer sends") {
                stream.isSinkClosed shouldBe true
                stream.closedConnections shouldContainExactly listOf(stream.connection)
                stream.connection.isOpen shouldBe false
            }

            then("only a debug record without a stack trace is logged, because a closed tab is no error") {
                records.forEach { record ->
                    record.level.intValue() shouldBeLessThanOrEqual Level.FINE.intValue()
                    record.thrown shouldBe null
                }
            }
        }

        `when`("another screen event is sent") {
            stream.sink.sent.clear()
            stream.connection.send("{}")

            then("nothing is sent") {
                stream.sent shouldBe emptyList()
                stream.closedConnections shouldContainExactly listOf(stream.connection)
            }
        }
    }

    given("an open stream whose send fails for another reason than a disconnected client") {
        val failure = IllegalArgumentException("fakeUnexpectedFailure")
        val stream = SseScreenEventConnectionFixture { CompletableFuture.failedFuture<Void>(CompletionException(failure)) }

        `when`("a screen event is sent") {
            val records = LogCapture(SseScreenEventConnection::class).use { logCapture ->
                stream.connection.send("{}")
                logCapture.records
            }

            then("the stream is closed and the failure is logged as information with its stack trace") {
                stream.isSinkClosed shouldBe true
                records.single { it.level == Level.INFO }.thrown!!.cause shouldBe failure
            }
        }
    }

    given("an open stream whose HTTP session has ended") {
        val stream = SseScreenEventConnectionFixture { CompletableFuture.completedFuture(null) }
        every { stream.httpSession.getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } throws
            IllegalStateException("fakeSessionInvalidated")

        `when`("a heartbeat is due") {
            stream.connection.sendHeartbeat()

            then(
                "the stream is closed without a heartbeat, so that the reconnect of the client gets a 403 and " +
                    "checks the login"
            ) {
                stream.sent shouldBe emptyList()
                stream.isSinkClosed shouldBe true
                stream.closedConnections shouldContainExactly listOf(stream.connection)
            }
        }
    }

    given("an open stream") {
        `when`("it is closed because its user signed out") {
            val stream = SseScreenEventConnectionFixture { CompletableFuture.completedFuture(null) }
            stream.connection.close(CloseReason.SIGNED_OUT)

            then("it closes without an event, because the reconnect of the client gets a 403 and checks the login") {
                stream.sent shouldBe emptyList()
                stream.isSinkClosed shouldBe true
                stream.closedConnections shouldContainExactly listOf(stream.connection)
            }
        }

        `when`("it is closed for a resync") {
            val stream = SseScreenEventConnectionFixture { CompletableFuture.completedFuture(null) }
            stream.connection.close(CloseReason.RESYNC)

            then("it closes without an event, so that the client reconnects and reads everything again") {
                stream.sent shouldBe emptyList()
                stream.isSinkClosed shouldBe true
                stream.sink.closeCount shouldBe 1
            }
        }
    }
})
