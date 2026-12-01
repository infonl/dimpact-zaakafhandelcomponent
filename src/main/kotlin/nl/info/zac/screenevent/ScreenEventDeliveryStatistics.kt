/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.log.ZacLogger
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.screenevent.log.ScreenEventDeliverySummarized
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Counts the routed delivery of screen events, to measure its load on OPA and Open Zaak and how far delivery lags
 * behind. Logs a summary at most once per [SUMMARY_INTERVAL].
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
@Suppress("TooManyFunctions")
class ScreenEventDeliveryStatistics {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventDeliveryStatistics::class)
        val SUMMARY_INTERVAL: Duration = Duration.ofMinutes(10)
    }

    private val eventsPerType = ConcurrentHashMap<ScreenEventType, AtomicLong>()
    private val messagesPerType = ConcurrentHashMap<ScreenEventType, AtomicLong>()
    private val zaakFactSources = ConcurrentHashMap<ZaakFactSource, AtomicLong>()
    private val totalDeliveryMillis = AtomicLong()
    private val pendingDeliveries = AtomicLong()
    private val maxPendingDeliveries = AtomicLong()
    private val rejectedEvents = AtomicLong()
    private val coalescedEvents = AtomicLong()
    private val retriedDeliveries = AtomicLong()
    private val resyncs = AtomicLong()
    private val lastSummary = AtomicReference<Instant?>(null)

    internal var clock: Clock = Clock.systemUTC()

    fun recordZaakFacts(source: ZaakFactSource) {
        zaakFactSources.computeIfAbsent(source) { AtomicLong() }.incrementAndGet()
    }

    fun recordDelivery(type: ScreenEventType, messages: Int, duration: Duration) {
        eventsPerType.computeIfAbsent(type) { AtomicLong() }.incrementAndGet()
        messagesPerType.computeIfAbsent(type) { AtomicLong() }.addAndGet(messages.toLong())
        totalDeliveryMillis.addAndGet(duration.toMillis())
        logSummaryWhenDue()
    }

    /**
     * A screen event was handed to the delivery executor and waits for, or is in, its delivery.
     */
    fun recordDeliveryQueued() {
        val pending = pendingDeliveries.incrementAndGet()
        maxPendingDeliveries.accumulateAndGet(pending, ::maxOf)
    }

    fun recordDeliveryFinished() {
        pendingDeliveries.decrementAndGet()
    }

    fun pendingDeliveries() = pendingDeliveries.get()

    fun recordRejected() {
        rejectedEvents.incrementAndGet()
    }

    fun recordCoalesced() {
        coalescedEvents.incrementAndGet()
    }

    fun recordRetry() {
        retriedDeliveries.incrementAndGet()
    }

    fun recordResync() {
        resyncs.incrementAndGet()
    }

    fun summary() = ScreenEventDeliverySummarized(
        eventsPerType = eventsPerType.countsSortedByKey(),
        messagesPerType = messagesPerType.countsSortedByKey(),
        zaakFactsPerSource = zaakFactSources.countsSortedByKey(),
        durationMs = totalDeliveryMillis.get(),
        pendingDeliveries = pendingDeliveries.get(),
        maxPendingDeliveries = maxPendingDeliveries.get(),
        rejectedEvents = rejectedEvents.get(),
        coalescedEvents = coalescedEvents.get(),
        retriedDeliveries = retriedDeliveries.get(),
        resyncs = resyncs.get()
    )

    private fun logSummaryWhenDue() {
        val now = clock.instant()
        val previous = lastSummary.get()
        if (previous == null) {
            lastSummary.compareAndSet(null, now)
        } else if (Duration.between(previous, now) >= SUMMARY_INTERVAL && lastSummary.compareAndSet(previous, now)) {
            LOG.info(summary())
        }
    }

    private fun <K : Comparable<K>> Map<K, AtomicLong>.countsSortedByKey(): Map<K, Long> =
        entries.sortedBy { it.key }.associate { it.key to it.value.get() }
}
