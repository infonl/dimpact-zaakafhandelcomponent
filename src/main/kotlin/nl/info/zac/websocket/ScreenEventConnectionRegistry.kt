/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import jakarta.enterprise.context.ApplicationScoped
import jakarta.websocket.CloseReason
import jakarta.websocket.Session
import nl.info.zac.log.ZacLogger
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.log.WebSocketCloseFailed
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventConnectionRegistry {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventConnectionRegistry::class)

        /**
         * Tells the client that it may have missed screen events, so that it reconnects and reads everything again.
         */
        val RESYNC_CLOSE_REASON = CloseReason(CloseReason.CloseCodes.getCloseCode(4000), "resync")

        /**
         * The close code with which ZAC also denies a connection without a logged-in user, so that the client checks
         * the login with a REST call before it reconnects, instead of reconnecting in a loop.
         */
        val SIGNED_OUT_CLOSE_REASON = CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "signed out")
    }

    private val connections = ConcurrentHashMap<Session, ScreenEventConnection>()
    private val registeredAt = ConcurrentHashMap<Session, Instant>()
    private val httpSessionIds = ConcurrentHashMap<Session, String>()

    internal var clock: Clock = Clock.systemUTC()

    fun register(session: Session, connection: ScreenEventConnection, httpSessionId: String) {
        registeredAt[session] = clock.instant()
        httpSessionIds[session] = httpSessionId
        connections[session] = connection
    }

    fun unregister(session: Session) {
        connections.remove(session)
        registeredAt.remove(session)
        httpSessionIds.remove(session)
    }

    fun listConnections(): Collection<ScreenEventConnection> = connections.values.toList()

    fun listSessions(): Set<Session> = connections.keys.toSet()

    /**
     * Closes every open connection that was registered before [instant] with [RESYNC_CLOSE_REASON]. A connection
     * registered later read everything again when it connected.
     *
     * @return the number of connections that were closed
     */
    fun closeForResync(registeredBefore: Instant): Int {
        val openSessions = registeredAt.filterValues { it.isBefore(registeredBefore) }.keys.filter { it.isOpen }
        openSessions.forEach { it.closeQuietly(RESYNC_CLOSE_REASON) }
        return openSessions.size
    }

    /**
     * Closes the open connections of the HTTP session that signs out with [SIGNED_OUT_CLOSE_REASON], so that no
     * screen event reaches a tab after its user signed out.
     *
     * @return the number of connections that were closed
     */
    fun closeForSignOut(httpSessionId: String): Int {
        val openSessions = httpSessionIds.filterValues { it == httpSessionId }.keys.filter { it.isOpen }
        openSessions.forEach { it.closeQuietly(SIGNED_OUT_CLOSE_REASON) }
        return openSessions.size
    }

    private fun Session.closeQuietly(closeReason: CloseReason) {
        try {
            close(closeReason)
        } catch (ioException: IOException) {
            LOG.fine(WebSocketCloseFailed(sessionId = id), ioException)
        }
    }
}
