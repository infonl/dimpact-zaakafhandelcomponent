/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import jakarta.inject.Inject
import jakarta.servlet.http.HttpSession
import jakarta.websocket.CloseReason
import jakarta.websocket.CloseReason.CloseCodes.VIOLATED_POLICY
import jakarta.websocket.EndpointConfig
import jakarta.websocket.OnClose
import jakarta.websocket.OnError
import jakarta.websocket.OnMessage
import jakarta.websocket.OnOpen
import jakarta.websocket.Session
import jakarta.websocket.server.ServerEndpoint
import nl.info.zac.authentication.LoggedInUserProvider.Companion.LOGGED_IN_USER_SESSION_ATTRIBUTE
import nl.info.zac.authentication.getLoggedInUser
import nl.info.zac.websocket.WebsocketHandshakeInterceptor.Companion.HTTP_SESSION
import java.io.IOException
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger

@ServerEndpoint(
    value = "/websocket",
    configurator = WebsocketHandshakeInterceptor::class
)
class WebSocketServerEndPoint @Inject constructor(
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry
) {
    companion object {
        private val LOG = Logger.getLogger(WebSocketServerEndPoint::class.java.name)
        const val CLIENT_ID_PARAMETER = "clientId"
    }

    @OnOpen
    fun open(session: Session, conf: EndpointConfig) {
        val httpSession = conf.userProperties[HTTP_SESSION] as? HttpSession
        val loggedInUser = httpSession?.let(::getLoggedInUser)
        if (httpSession == null || loggedInUser == null) {
            denyAccess(session, "no logged in user")
        } else {
            session.userProperties[LOGGED_IN_USER_SESSION_ATTRIBUTE] = loggedInUser.username
            screenEventConnectionRegistry.register(
                session,
                WebSocketScreenEventConnection(session, httpSession, tabId(session))
            )
            LOG.fine { "WebSocket open for ${user(session)}" }
        }
    }

    /**
     * A tab that still runs a frontend from before ZAC sent every event by audience sends subscription messages.
     * They are ignored, because without a handler the server would close the connection and the tab would keep
     * reconnecting until it is reloaded.
     */
    @OnMessage
    fun ignoreMessage(@Suppress("UNUSED_PARAMETER") message: String, session: Session) {
        LOG.fine { "WebSocket message ignored for ${user(session)}" }
    }

    @OnError
    fun log(session: Session, exception: Throwable) {
        val message = exception.message ?: exception.javaClass.simpleName
        LOG.log(Level.INFO, "WebSocket error for ${user(session)} ($message)", exception)
    }

    @OnClose
    fun close(session: Session, reason: CloseReason) {
        LOG.fine { "WebSocket closed for ${user(session)} (${CloseReason.CloseCodes.getCloseCode(reason.closeCode.code)})" }
        screenEventConnectionRegistry.unregister(session)
    }

    private fun denyAccess(session: Session, reason: String) {
        LOG.fine { "Open WebSocket denied for ${user(session)} ($reason)" }
        try {
            // According to the RFC, this close reason should be used if the other reasons are not applicable.
            session.close(CloseReason(VIOLATED_POLICY, reason))
        } catch (ioException: IOException) {
            log(session, ioException)
        }
    }

    private fun tabId(session: Session) =
        parseTabId(session.requestParameterMap[CLIENT_ID_PARAMETER]?.firstOrNull())
            ?: UUID.randomUUID().toString()

    private fun user(session: Session): String {
        val medewerker = session.userProperties[LOGGED_IN_USER_SESSION_ATTRIBUTE] as String?
        return if (medewerker != null) "user $medewerker" else "session ${session.id}"
    }
}
