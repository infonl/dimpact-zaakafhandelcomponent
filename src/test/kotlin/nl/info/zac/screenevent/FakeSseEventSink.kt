/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import jakarta.ws.rs.sse.OutboundSseEvent
import jakarta.ws.rs.sse.SseEventSink
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage

/**
 * A stream to a client; [sendResult] decides whether a send is delivered, fails or never completes.
 */
class FakeSseEventSink(private val sendResult: () -> CompletableFuture<*> = { CompletableFuture.completedFuture(null) }) :
    SseEventSink {
    val sent = mutableListOf<FakeSseEvent>()
    var closeCount = 0
        private set

    override fun isClosed() = closeCount > 0

    override fun send(event: OutboundSseEvent): CompletionStage<*> {
        sent.add(event as FakeSseEvent)
        return sendResult()
    }

    override fun close() {
        closeCount++
    }
}
