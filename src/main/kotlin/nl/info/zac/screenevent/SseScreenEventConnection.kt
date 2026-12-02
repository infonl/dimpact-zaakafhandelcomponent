/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import jakarta.servlet.http.HttpSession
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.sse.OutboundSseEvent
import jakarta.ws.rs.sse.Sse
import jakarta.ws.rs.sse.SseEventSink
import nl.info.zac.authentication.getLoggedInUser
import nl.info.zac.log.Employee
import nl.info.zac.log.ZacLogger
import nl.info.zac.screenevent.log.ScreenEventStreamClosed
import nl.info.zac.screenevent.log.ScreenEventStreamSendFailed
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One browser tab that receives screen events as server-sent events.
 *
 * A screen event is an unnamed event, so the browser hands it to the `message` listener of its `EventSource`.
 * Closing the stream is all it takes to make the client act: its `EventSource` reconnects by itself, and that request
 * gets a 403 once the session has ended.
 */
class SseScreenEventConnection(
    private val sink: SseEventSink,
    private val sse: Sse,
    private val httpSession: HttpSession,
    override val tabId: String,
    private val employee: Employee,
    private val onClosed: (SseScreenEventConnection) -> Unit
) : ScreenEventConnection {
    companion object {
        private val LOG = ZacLogger.getLogger(SseScreenEventConnection::class)

        /** The frontend uses it only to tell a quiet stream from a dead one. */
        const val HEARTBEAT_EVENT = "heartbeat"

        // an EventSource does not dispatch an event with empty data
        private const val EVENT_DATA = "1"

        internal const val SEND_FAILED_REASON = "screen event not delivered"
        internal const val HEARTBEAT_NOT_DELIVERED_REASON = "previous heartbeat not delivered"
        internal const val HEARTBEAT_FAILED_REASON = "heartbeat not delivered"
        internal const val CLIENT_GONE_REASON = "client disconnected"
    }

    enum class CloseReason(val description: String) {
        RESYNC("resync"),
        SIGNED_OUT("signed out")
    }

    private val closed = AtomicBoolean(false)
    private val heartbeatPending = AtomicBoolean(false)

    val isOpen get() = !closed.get() && !sink.isClosed

    override fun loggedInUser() = getLoggedInUser(httpSession)

    override fun send(json: String) {
        send(sse.newEventBuilder().mediaType(MediaType.APPLICATION_JSON_TYPE).data(json).build(), SEND_FAILED_REASON)
    }

    /**
     * Sends [HEARTBEAT_EVENT], or closes the stream when the previous heartbeat is still not delivered: the client
     * has then not read for a whole interval. With [reconnectDelayMillis] it also tells the `EventSource` how long
     * to wait before it reconnects after the stream drops.
     */
    fun sendHeartbeat(reconnectDelayMillis: Long? = null) {
        if (loggedInUser() == null) {
            close(CloseReason.SIGNED_OUT)
            return
        }
        if (!heartbeatPending.compareAndSet(false, true)) {
            closeAfterFailedSend(HEARTBEAT_NOT_DELIVERED_REASON, null)
            return
        }
        val heartbeat = sse.newEventBuilder()
            .name(HEARTBEAT_EVENT)
            .mediaType(MediaType.TEXT_PLAIN_TYPE)
            .data(EVENT_DATA)
            .apply { reconnectDelayMillis?.let(::reconnectDelay) }
            .build()
        send(heartbeat, HEARTBEAT_FAILED_REASON) { heartbeatPending.set(false) }
    }

    fun close(closeReason: CloseReason) = closeSink(closeReason.description)

    private fun send(event: OutboundSseEvent, failureReason: String, onDelivered: () -> Unit = {}) {
        if (!isOpen) return
        try {
            sink.send(event).whenComplete { _, throwable ->
                if (throwable == null) onDelivered() else closeAfterFailedSend(failureReason, throwable)
            }
        } catch (illegalStateException: IllegalStateException) {
            // the sink closed between the check and the send
            closeAfterFailedSend(failureReason, illegalStateException)
        }
    }

    private fun closeAfterFailedSend(reason: String, throwable: Throwable?) {
        if (closed.get()) return
        if (throwable.isClientGone()) {
            closeSink(CLIENT_GONE_REASON)
            return
        }
        LOG.info(ScreenEventStreamSendFailed(reason = reason, employee = employee, tabId = tabId), throwable)
        closeSink(reason)
    }

    private fun closeSink(reason: String) {
        if (!closed.compareAndSet(false, true)) return
        try {
            sink.close()
        } catch (_: IOException) {
            // the client is already gone, which is what closing the stream should achieve
        }
        LOG.fine(ScreenEventStreamClosed(reason = reason, employee = employee, tabId = tabId))
        onClosed(this)
    }

    private fun Throwable?.isClientGone() =
        generateSequence(this) { throwable -> throwable.cause?.takeUnless { it === throwable } }
            .any { it is IOException }
}
