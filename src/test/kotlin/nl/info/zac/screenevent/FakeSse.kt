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
