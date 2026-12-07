/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import io.mockk.every
import io.mockk.mockk
import jakarta.servlet.http.HttpSession
import nl.info.zac.authentication.LoggedInUserProvider.Companion.LOGGED_IN_USER_SESSION_ATTRIBUTE
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.log.Employee
import java.util.concurrent.CompletableFuture

/**
 * An [SseScreenEventConnection] on a [FakeSseEventSink]; [sendResult] decides whether a send is delivered, fails or
 * never completes.
 */
class SseScreenEventConnectionFixture(
    val httpSession: HttpSession = mockk<HttpSession> {
        every { getAttribute(LOGGED_IN_USER_SESSION_ATTRIBUTE) } returns createLoggedInUser()
    },
    sendResult: () -> CompletableFuture<*>
) {
    val sink = FakeSseEventSink(sendResult)
    val closedConnections = mutableListOf<SseScreenEventConnection>()
    val sent get() = sink.sent.map { "${it.name ?: "message"}:${it.data}" }
    val isSinkClosed get() = sink.isClosed
    val connection = SseScreenEventConnection(
        sink = sink,
        sse = FakeSse(),
        httpSession = httpSession,
        tabId = "fakeTabId",
        employee = Employee("fakeUsername"),
        onClosed = { closedConnections.add(it) }
    )
}
