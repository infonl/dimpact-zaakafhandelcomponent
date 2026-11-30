/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.delivery

import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.event.ScreenEventDeliveryExecutor
import nl.info.zac.log.ZacLogger
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.log.ScreenEventDeliveryRejected
import nl.info.zac.websocket.log.ScreenEventHandlingFailed
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Runs a later step of a screen event delivery on the delivery executor, after a delay. The timer thread only
 * hands the step over, so it never waits for Open Zaak or OPA.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventDeliveryScheduler @Inject constructor(
    @ScreenEventDeliveryExecutor
    private val screenEventDeliveryExecutor: Executor,
    private val screenEventDeliveryStatistics: ScreenEventDeliveryStatistics
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventDeliveryScheduler::class)
    }

    private lateinit var timer: ScheduledExecutorService

    @PostConstruct
    fun start() {
        timer = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "screen-event-delivery-timer").apply { isDaemon = true }
        }
    }

    @PreDestroy
    fun stop() {
        if (this::timer.isInitialized) timer.shutdownNow()
    }

    fun runLater(event: ScreenEvent, delay: Duration, step: () -> Unit) {
        timer.schedule({ handOver(event, step) }, delay.toMillis(), TimeUnit.MILLISECONDS)
    }

    private fun handOver(event: ScreenEvent, step: () -> Unit) {
        try {
            screenEventDeliveryExecutor.execute { runGuarded(step) }
        } catch (_: RejectedExecutionException) {
            screenEventDeliveryStatistics.recordRejected()
            LOG.warning(
                ScreenEventDeliveryRejected(
                    opcode = event.opcode,
                    screenEventType = event.objectType,
                    pendingDeliveries = screenEventDeliveryStatistics.pendingDeliveries()
                )
            )
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun runGuarded(step: () -> Unit) {
        try {
            step()
        } catch (throwable: Throwable) {
            LOG.warning(ScreenEventHandlingFailed, throwable)
        }
    }
}
