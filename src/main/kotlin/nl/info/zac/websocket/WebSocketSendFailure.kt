/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import jakarta.websocket.CloseReason
import jakarta.websocket.CloseReason.CloseCodes.UNEXPECTED_CONDITION
import jakarta.websocket.Session
import nl.info.zac.authentication.LoggedInUserProvider.Companion.LOGGED_IN_USER_SESSION_ATTRIBUTE
import nl.info.zac.log.Employee
import nl.info.zac.websocket.log.WebSocketSendFailed
import java.io.IOException

/**
 * Closes a connection that could not be sent a frame, so that the client reconnects and refetches what it missed
 * instead of keeping a connection that silently lost events.
 */
internal fun Session.closeAfterFailedSend(reason: String): WebSocketSendFailed {
    try {
        if (isOpen) {
            close(CloseReason(UNEXPECTED_CONDITION, reason))
        }
    } catch (_: IOException) {
        // the connection is already gone, which is what closing it should achieve
    }
    return WebSocketSendFailed(reason = reason, employee = employee(), sessionId = id)
}

internal fun Session.employee() = (userProperties[LOGGED_IN_USER_SESSION_ATTRIBUTE] as String?)?.let(::Employee)
