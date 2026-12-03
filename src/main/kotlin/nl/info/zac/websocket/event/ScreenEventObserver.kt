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
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.delivery.RoutedScreenEventDelivery
import nl.info.zac.websocket.log.ScreenEventHandlingFailed
import nl.info.zac.websocket.log.ScreenEventReceived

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
    override fun onFire(@ObservesAsync event: ScreenEvent) =
        ZacLogger.withUnitOfWork(UnitOfWorkType.CDI_EVENT) { unitOfWork ->
            unitOfWork.cdiEventType = ScreenEvent::class.simpleName
            try {
                // Not the object ID: for some screen events, such as SIGNALERINGEN, it is a username
                LOG.fine(ScreenEventReceived(opcode = event.opcode.toString(), screenEventType = event.objectType.toString()))
                routedScreenEventDelivery.deliver(event)
            } catch (throwable: Throwable) {
                unitOfWork.caughtFailure = throwable
                LOG.warning(ScreenEventHandlingFailed, throwable)
            }
        }
}
