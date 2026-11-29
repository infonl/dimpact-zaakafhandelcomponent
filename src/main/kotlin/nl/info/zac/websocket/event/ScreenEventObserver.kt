/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.event

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.ObservesAsync
import jakarta.inject.Inject
import jakarta.inject.Named
import nl.info.zac.event.AbstractEventObserver
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.delivery.RoutedScreenEventDelivery
import java.util.logging.Level
import java.util.logging.Logger

/**
 * This bean listens for [ScreenEvent]s and forwards each one to the browsers whose user may read it.
 */
@Named
@ApplicationScoped
@NoArgConstructor
@AllOpen
class ScreenEventObserver @Inject constructor(
    private val routedScreenEventDelivery: RoutedScreenEventDelivery
) : AbstractEventObserver<ScreenEvent>() {
    companion object {
        private val LOG = Logger.getLogger(ScreenEventObserver::class.java.name)
    }

    @Suppress("TooGenericExceptionCaught")
    override fun onFire(@ObservesAsync event: ScreenEvent) {
        try {
            LOG.fine { "Received screen event: $event" }
            routedScreenEventDelivery.deliver(event)
        } catch (throwable: Throwable) {
            LOG.log(Level.WARNING, "asynchronous guard", throwable)
        }
    }
}
