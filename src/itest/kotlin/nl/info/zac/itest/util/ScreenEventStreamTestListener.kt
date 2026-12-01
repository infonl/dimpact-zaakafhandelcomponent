/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.util

import io.github.oshai.kotlinlogging.KotlinLogging
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

private val logger = KotlinLogging.logger {}

/**
 * Collects the screen events that ZAC sends to a screen event stream. ZAC sends every screen event to every stream
 * whose user may read it, so a stream also receives the events that other tests cause. Use [screenEventsFor] to
 * select the events of one object.
 */
class ScreenEventStreamTestListener : EventSourceListener() {
    // the stream reader thread appends while the test thread iterates
    val messagesReceived: MutableList<String> = CopyOnWriteArrayList()

    /** The named events, such as `heartbeat` and `signed-out`, in the order they arrived. */
    val namedEventsReceived: MutableList<String> = CopyOnWriteArrayList()

    @Volatile
    var isOpen = false
        private set

    @Volatile
    var failureStatusCode: Int? = null
        private set

    /**
     * The received screen events of the given [objectType] whose `objectId.resource` is the given [resource].
     */
    fun screenEventsFor(objectType: String, resource: Any): List<JSONObject> =
        messagesReceived
            .mapNotNull(::toJsonObjectOrNull)
            .filter {
                it.optString("objectType") == objectType &&
                    it.optJSONObject("objectId")?.optString("resource") == resource.toString()
            }

    private fun toJsonObjectOrNull(message: String): JSONObject? =
        try {
            JSONObject(message)
        } catch (_: JSONException) {
            null
        }

    override fun onOpen(eventSource: EventSource, response: Response) {
        isOpen = true
    }

    override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
        if (type == null || type == "message") {
            logger.info { "Receiving screen event: '$data'" }
            messagesReceived.add(data)
        } else {
            namedEventsReceived.add(type)
        }
    }

    override fun onClosed(eventSource: EventSource) {
        isOpen = false
        logger.info { "Screen event stream closed" }
    }

    override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
        isOpen = false
        failureStatusCode = response?.code
        logger.info { "Failure on screen event stream: $t ${response?.let { ", response: '$response'" }}" }
    }
}
