/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.event

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.ObservesAsync
import jakarta.inject.Inject
import jakarta.inject.Named
import nl.info.zac.event.AbstractEventObserver
import nl.info.zac.log.ZacLogger
import nl.info.zac.screenevent.delivery.RoutedScreenEventDelivery
import nl.info.zac.screenevent.log.ScreenEventHandlingFailed
import nl.info.zac.screenevent.log.ScreenEventReceived
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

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
        private val LOG = ZacLogger.getLogger(ScreenEventObserver::class)
    }

    @Suppress("TooGenericExceptionCaught")
    override fun onFire(@ObservesAsync event: ScreenEvent) {
        try {
            // Not the object ID: for some screen events, such as SIGNALERINGEN, it is a username
            LOG.fine (ScreenEventReceived(opcode = event.opcode.toString(), screenEventType = event.objectType.toString()))
            routedScreenEventDelivery.deliver(event)
        } catch (throwable: Throwable) {
            LOG.warning(ScreenEventHandlingFailed, throwable)
        }
    }
}
