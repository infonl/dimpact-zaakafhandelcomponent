/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.delivery

import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.event.ScreenEventDeliveryExecutor
import nl.info.zac.log.ZacLogger
import nl.info.zac.screenevent.ScreenEventDeliveryStatistics
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.log.ScreenEventDeliveryRejected
import nl.info.zac.screenevent.log.ScreenEventHandlingFailed
import nl.info.zac.screenevent.log.ScreenEventsResyncedAfterRejection
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The timer thread only hands a step over to the delivery executor, so that it never waits for Open Zaak or OPA.
 *
 * The clients that were connected when an event was rejected are made to read everything again
 * [RESYNC_DELAY_AFTER_REJECTION] later, so that the executor had time to drain, and once for all the rejections in
 * that time, so that an overload does not make them read everything again for every event.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventDeliveryScheduler @Inject constructor(
    @ScreenEventDeliveryExecutor
    private val screenEventDeliveryExecutor: Executor,
    private val screenEventDeliveryStatistics: ScreenEventDeliveryStatistics,
    private val screenEventResync: ScreenEventResync
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventDeliveryScheduler::class)
        val RESYNC_DELAY_AFTER_REJECTION: Duration = Duration.ofSeconds(5)
    }

    private lateinit var timer: ScheduledExecutorService
    private val lastRejection = AtomicReference<Instant?>()

    internal var clock: Clock = Clock.systemUTC()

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

    fun runLater(event: ScreenEvent, delay: Duration, step: () -> Unit, rejected: () -> Unit = {}) {
        timer.schedule({ handOver(event, step, rejected) }, delay.toMillis(), TimeUnit.MILLISECONDS)
    }

    fun rejected(event: ScreenEvent) {
        screenEventDeliveryStatistics.recordRejected()
        LOG.warning(
            ScreenEventDeliveryRejected(
                opcode = event.opcode,
                screenEventType = event.objectType,
                pendingDeliveries = screenEventDeliveryStatistics.pendingDeliveries()
            )
        )
        if (lastRejection.getAndSet(clock.instant()) == null) {
            timer.schedule(::resyncAfterRejections, RESYNC_DELAY_AFTER_REJECTION.toMillis(), TimeUnit.MILLISECONDS)
        }
    }

    private fun handOver(event: ScreenEvent, step: () -> Unit, rejected: () -> Unit) {
        try {
            screenEventDeliveryExecutor.execute { runGuarded(step) }
        } catch (_: RejectedExecutionException) {
            runGuarded(rejected)
            rejected(event)
        }
    }

    internal fun resyncAfterRejections() {
        lastRejection.getAndSet(null)?.let { rejectedAt ->
            screenEventDeliveryStatistics.recordResync()
            val closedConnections = screenEventResync.resyncConnectedBefore(rejectedAt.plusNanos(1))
            LOG.warning(ScreenEventsResyncedAfterRejection(closedConnections = closedConnections))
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
