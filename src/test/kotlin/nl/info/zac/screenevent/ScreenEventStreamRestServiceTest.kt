/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.longs.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.servlet.http.HttpSession
import nl.info.zac.authentication.createLoggedInUser
import java.util.UUID

class ScreenEventStreamRestServiceTest : BehaviorSpec({
    val sse = FakeSse()

    fun response() = mockk<HttpServletResponse> { every { setHeader(any(), any()) } just runs }

    given("a tab of a logged-in user that opens its stream") {
        val registry = mockk<ScreenEventConnectionRegistry>()
        val connection = slot<SseScreenEventConnection>()
        every { registry.register(capture(connection), "fakeHttpSessionId") } just runs
        val httpSession = mockk<HttpSession> {
            every { id } returns "fakeHttpSessionId"
            every { getAttribute("logged-in-user") } returns createLoggedInUser()
        }
        val request = mockk<HttpServletRequest> { every { getSession(false) } returns httpSession }
        val response = response()
        val tabId = UUID.randomUUID().toString()

        `when`("the stream is opened") {
            val sink = FakeSseEventSink()
            ScreenEventStreamRestService(registry).open(
                tabIdParameter = tabId,
                sink = sink,
                sse = sse,
                request = request,
                response = response
            )

            then(
                "the stream is registered for that tab, and a heartbeat tells the client it is open and how long " +
                    "to wait before a reconnect, randomly, so that not all tabs reconnect at once after a restart"
            ) {
                connection.captured.tabId shouldBe tabId
                sink.sent.map { it.name } shouldBe listOf("heartbeat")
                sink.sent.single().reconnectDelay shouldBeInRange 1_000L..6_000L
            }

            then("no proxy buffers or caches the stream") {
                verify(exactly = 1) {
                    response.setHeader("X-Accel-Buffering", "no")
                    response.setHeader("Cache-Control", "no-cache")
                }
            }
        }
    }

    given("a tab that sends a tab id that is not a UUID") {
        val registry = mockk<ScreenEventConnectionRegistry>()
        val connection = slot<SseScreenEventConnection>()
        every { registry.register(capture(connection), any()) } just runs
        val httpSession = mockk<HttpSession> {
            every { id } returns "fakeHttpSessionId"
            every { getAttribute("logged-in-user") } returns createLoggedInUser()
        }
        val request = mockk<HttpServletRequest> { every { getSession(false) } returns httpSession }

        `when`("the stream is opened") {
            ScreenEventStreamRestService(registry).open(
                tabIdParameter = "fakeNotAUuid",
                sink = FakeSseEventSink(),
                sse = sse,
                request = request,
                response = response()
            )

            then("the stream gets a tab id of its own") {
                connection.captured.tabId shouldNotBe "fakeNotAUuid"
                UUID.fromString(connection.captured.tabId).toString() shouldBe connection.captured.tabId
            }
        }
    }

    given("a tab whose session ended after the request was authorized") {
        val registry = mockk<ScreenEventConnectionRegistry>()
        val request = mockk<HttpServletRequest> { every { getSession(false) } returns null }
        val sink = FakeSseEventSink()

        `when`("the stream is opened") {
            ScreenEventStreamRestService(registry).open(
                tabIdParameter = null,
                sink = sink,
                sse = sse,
                request = request,
                response = response()
            )

            then("the stream closes without an event and without being registered, so that the reconnect gets a 403") {
                sink.sent shouldBe emptyList()
                sink.closeCount shouldBe 1
                verify(exactly = 0) { registry.register(any(), any()) }
            }
        }
    }
})
