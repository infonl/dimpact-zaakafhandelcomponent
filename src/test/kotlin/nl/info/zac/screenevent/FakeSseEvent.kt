/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.sse.OutboundSseEvent
import java.lang.reflect.Type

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
