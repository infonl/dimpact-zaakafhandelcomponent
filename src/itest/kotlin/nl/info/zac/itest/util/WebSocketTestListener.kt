/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.util

import io.github.oshai.kotlinlogging.KotlinLogging
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

private val logger = KotlinLogging.logger {}

/**
 * Collects the messages that ZAC sends to a websocket. ZAC sends every screen event to every connection whose user
 * may read it, so a connection also receives the events that other tests cause. Use [screenEventsFor] to select the
 * events of one object.
 */
class WebSocketTestListener(private val textsToBeSentOnOpen: List<String> = emptyList()) : WebSocketListener() {
    constructor(textToBeSentOnOpen: String?) : this(listOfNotNull(textToBeSentOnOpen))

    companion object {
        // as defined by the official websocket specification
        private const val NORMAL_CLOSURE_STATUS = 1000
    }

    // the websocket reader thread appends while the test thread iterates
    val messagesReceived: MutableList<String> = CopyOnWriteArrayList()

    @Volatile
    var isOpen = false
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

    override fun onOpen(webSocket: WebSocket, response: Response) {
        isOpen = true
        textsToBeSentOnOpen.forEach { webSocket.send(it) }
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
        logger.info { "Receiving websocket text message: '$text'" }
        messagesReceived.add(text)
    }

    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
        logger.info { "Receiving websocket bytestring message: '${bytes.hex()}'" }
        messagesReceived.add(bytes.hex())
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        isOpen = false
        webSocket.close(NORMAL_CLOSURE_STATUS, null)
        logger.info { "Closing websocket with code: '$code' and reason: '$reason'" }
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        isOpen = false
        logger.info { "Failure on websocket: $t ${response?.let { ", response: '$response'" }}" }
    }
}
