/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import jakarta.servlet.http.HttpSession
import jakarta.websocket.Session
import nl.info.zac.authentication.getLoggedInUser

class WebSocketScreenEventConnection(
    private val session: Session,
    private val httpSession: HttpSession,
    override val tabId: String
) : ScreenEventConnection {
    override fun loggedInUser() = getLoggedInUser(httpSession)

    override fun send(json: String) {
        session.asyncRemote.sendText(json)
    }
}
