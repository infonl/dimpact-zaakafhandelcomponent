/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.delivery

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty

@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventDeliveryConfiguration @Inject constructor(
    @ConfigProperty(name = "WEBSOCKET_ROUTED_DELIVERY", defaultValue = "false")
    private val isRoutedDeliveryEnabled: Boolean
) {
    /**
     * When `true`, ZAC sends every screen event to the connections whose user may read it and ignores the
     * subscriptions of the clients. When `false`, it sends an event only to the clients that subscribed to it.
     */
    fun isRoutedDeliveryEnabled() = isRoutedDeliveryEnabled
}
