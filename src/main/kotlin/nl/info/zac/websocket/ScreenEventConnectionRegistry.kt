/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import jakarta.enterprise.context.ApplicationScoped
import jakarta.websocket.Session
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.util.concurrent.ConcurrentHashMap

@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventConnectionRegistry {
    private val connections = ConcurrentHashMap<Session, ScreenEventConnection>()

    fun register(session: Session, connection: ScreenEventConnection) {
        connections[session] = connection
    }

    fun unregister(session: Session) {
        connections.remove(session)
    }

    fun listConnections(): Collection<ScreenEventConnection> = connections.values.toList()

    fun listSessions(): Set<Session> = connections.keys.toSet()
}
