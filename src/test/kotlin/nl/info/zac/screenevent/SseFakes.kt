/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import jakarta.ws.rs.core.GenericType
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.sse.OutboundSseEvent
import jakarta.ws.rs.sse.Sse
import jakarta.ws.rs.sse.SseBroadcaster
import jakarta.ws.rs.sse.SseEventSink
import java.lang.reflect.Type
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage

/**
 * A sent server-sent event; [name] is `null` for an unnamed event.
 */
data class FakeSseEvent(
    private val name: String?,
    private val data: Any?,
    private val reconnectDelay: Long = -1L
) : OutboundSseEvent {
    override fun getName() = name
    override fun getData() = data
    override fun getId(): String? = null
    override fun getComment(): String? = null
    override fun getReconnectDelay() = reconnectDelay
    override fun isReconnectDelaySet() = reconnectDelay >= 0
    override fun getType(): Class<*> = data?.javaClass ?: Any::class.java
    override fun getGenericType(): Type = getType()
    override fun getMediaType(): MediaType = MediaType.TEXT_PLAIN_TYPE
}

class FakeSse : Sse {
    override fun newEventBuilder(): OutboundSseEvent.Builder = Builder()

    override fun newBroadcaster(): SseBroadcaster = throw UnsupportedOperationException()

    private class Builder : OutboundSseEvent.Builder {
        private var name: String? = null
        private var data: Any? = null
        private var reconnectDelay = -1L

        override fun id(id: String?) = this
        override fun name(name: String?) = apply { this.name = name }
        override fun reconnectDelay(milliseconds: Long) = apply { reconnectDelay = milliseconds }
        override fun mediaType(mediaType: MediaType?) = this
        override fun comment(comment: String?) = this
        override fun data(type: Class<*>?, data: Any?) = apply { this.data = data }
        override fun data(type: GenericType<*>?, data: Any?) = apply { this.data = data }
        override fun data(data: Any?) = apply { this.data = data }
        override fun build(): OutboundSseEvent = FakeSseEvent(name, data, reconnectDelay)
    }
}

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
