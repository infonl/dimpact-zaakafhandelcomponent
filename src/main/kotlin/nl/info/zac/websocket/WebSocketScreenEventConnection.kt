/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import jakarta.servlet.http.HttpSession
import jakarta.websocket.Session
import nl.info.zac.authentication.getLoggedInUser
import nl.info.zac.log.ZacLogger
import java.util.concurrent.atomic.AtomicBoolean

class WebSocketScreenEventConnection(
    private val session: Session,
    private val httpSession: HttpSession,
    override val tabId: String
) : ScreenEventConnection {
    companion object {
        private val LOG = ZacLogger.getLogger(WebSocketScreenEventConnection::class)
        internal const val SEND_FAILED_REASON = "screen event not delivered"
    }

    private val closedAfterFailedSend = AtomicBoolean(false)

    override fun loggedInUser() = getLoggedInUser(httpSession)

    override fun send(json: String) {
        session.asyncRemote.sendText(json) { result ->
            if (!result.isOK && closedAfterFailedSend.compareAndSet(false, true)) {
                LOG.info(session.closeAfterFailedSend(SEND_FAILED_REASON), result.exception)
            }
        }
    }
}
