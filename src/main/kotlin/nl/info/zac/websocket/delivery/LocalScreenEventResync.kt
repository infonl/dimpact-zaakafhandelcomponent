/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.delivery

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.ScreenEventConnectionRegistry
import java.time.Instant

/**
 * Closes the connections of this replica, so that their clients reconnect and read everything again.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class LocalScreenEventResync @Inject constructor(
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry
) : ScreenEventResync {
    override fun resyncConnectedBefore(instant: Instant) = screenEventConnectionRegistry.closeForResync(instant)
}
