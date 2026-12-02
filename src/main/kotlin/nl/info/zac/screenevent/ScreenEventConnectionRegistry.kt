/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.screenevent.SseScreenEventConnection.CloseReason
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Clock
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * The open screen event streams of this replica.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventConnectionRegistry {
    private data class Registration(val registeredAt: Instant, val httpSessionId: String)

    private val registrations = ConcurrentHashMap<SseScreenEventConnection, Registration>()

    internal var clock: Clock = Clock.systemUTC()

    fun register(connection: SseScreenEventConnection, httpSessionId: String) {
        registrations[connection] = Registration(clock.instant(), httpSessionId)
    }

    fun unregister(connection: SseScreenEventConnection) {
        registrations.remove(connection)
    }

    fun listConnections(): Collection<ScreenEventConnection> = openConnections()

    fun hasConnections() = openConnections().isNotEmpty()

    /**
     * The open streams. A stream whose client went away is only noticed when a send to it fails, so this also
     * forgets the streams that closed since.
     */
    fun openConnections(): List<SseScreenEventConnection> {
        registrations.keys.filterNot { it.isOpen }.forEach(registrations::remove)
        return registrations.keys.toList()
    }

    /**
     * Closes every open stream that was registered before [registeredBefore], so that its client reconnects and
     * reads everything again. A stream registered later read everything again when it connected.
     *
     * @return the number of streams that were closed
     */
    fun closeForResync(registeredBefore: Instant): Int =
        closeWhere(CloseReason.RESYNC) { it.registeredAt.isBefore(registeredBefore) }

    /**
     * Closes the open streams of the HTTP session that signs out, so that no screen event reaches a tab after its
     * user signed out.
     *
     * @return the number of streams that were closed
     */
    fun closeForSignOut(httpSessionId: String): Int =
        closeWhere(CloseReason.SIGNED_OUT) { it.httpSessionId == httpSessionId }

    private fun closeWhere(closeReason: CloseReason, predicate: (Registration) -> Boolean): Int {
        val connections = registrations.filterValues(predicate).keys.filter { it.isOpen }
        connections.forEach { it.close(closeReason) }
        return connections.size
    }
}
