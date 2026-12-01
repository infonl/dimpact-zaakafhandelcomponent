/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import jakarta.servlet.http.HttpSession
import nl.info.zac.log.Employee
import nl.info.zac.screenevent.SseScreenEventConnection.CloseReason
import java.util.concurrent.CompletableFuture

private class Stream(sendResult: () -> CompletableFuture<*>) {
    val sink = FakeSseEventSink(sendResult)
    val closedConnections = mutableListOf<SseScreenEventConnection>()
    val sent get() = sink.sent.map { "${it.name ?: "message"}:${it.data}" }
    val isSinkClosed get() = sink.isClosed
    val connection = SseScreenEventConnection(
        sink = sink,
        sse = FakeSse(),
        httpSession = mockk<HttpSession>(),
        tabId = "fakeTabId",
        employee = Employee("fakeUsername"),
        onClosed = { closedConnections.add(it) }
    )
}

class SseScreenEventConnectionTest : BehaviorSpec({
    given("an open stream whose sends are delivered") {
        val stream = Stream { CompletableFuture.completedFuture(null) }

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
        val stream = Stream { CompletableFuture<Void>() }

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

    given("an open stream whose send fails") {
        val stream = Stream { CompletableFuture.failedFuture<Void>(RuntimeException("fakeBrokenPipe")) }

        `when`("a screen event is sent") {
            stream.connection.send("{}")

            then("the stream is closed once and no longer sends") {
                stream.isSinkClosed shouldBe true
                stream.closedConnections shouldContainExactly listOf(stream.connection)
                stream.connection.isOpen shouldBe false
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

    given("an open stream") {
        `when`("it is closed because its user signed out") {
            val stream = Stream { CompletableFuture.completedFuture(null) }
            stream.connection.close(CloseReason.SIGNED_OUT)

            then("the client is told it signed out before the stream closes, so that it checks the login") {
                stream.sent shouldContainExactly listOf("signed-out:1")
                stream.isSinkClosed shouldBe true
                stream.closedConnections shouldContainExactly listOf(stream.connection)
            }
        }

        `when`("it is closed for a resync") {
            val stream = Stream { CompletableFuture.completedFuture(null) }
            stream.connection.close(CloseReason.RESYNC)

            then("it closes without an event, so that the client reconnects and reads everything again") {
                stream.sent shouldBe emptyList()
                stream.isSinkClosed shouldBe true
                stream.sink.closeCount shouldBe 1
            }
        }
    }
})
