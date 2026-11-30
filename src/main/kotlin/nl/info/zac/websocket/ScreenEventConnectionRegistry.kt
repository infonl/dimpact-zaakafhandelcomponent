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
    }

    private val connections = ConcurrentHashMap<Session, ScreenEventConnection>()
    private val registeredAt = ConcurrentHashMap<Session, Instant>()

    internal var clock: Clock = Clock.systemUTC()

    fun register(session: Session, connection: ScreenEventConnection) {
        registeredAt[session] = clock.instant()
        connections[session] = connection
    }

    fun unregister(session: Session) {
        connections.remove(session)
        registeredAt.remove(session)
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
        openSessions.forEach { session ->
            try {
                session.close(RESYNC_CLOSE_REASON)
            } catch (ioException: IOException) {
                LOG.fine(WebSocketCloseFailed(sessionId = session.id), ioException)
            }
        }
        return openSessions.size
    }
}
