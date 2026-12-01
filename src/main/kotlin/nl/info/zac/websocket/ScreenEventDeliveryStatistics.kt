/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.log.ZacLogger
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.event.ScreenEventType
import nl.info.zac.websocket.log.ScreenEventDeliverySummarized
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Counts the routed delivery of screen events, to measure its load on OPA and Open Zaak. Logs a summary at most
 * once per [SUMMARY_INTERVAL].
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventDeliveryStatistics {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventDeliveryStatistics::class)
        val SUMMARY_INTERVAL: Duration = Duration.ofMinutes(10)
    }

    private val eventsPerType = ConcurrentHashMap<ScreenEventType, AtomicLong>()
    private val messagesPerType = ConcurrentHashMap<ScreenEventType, AtomicLong>()
    private val zaakFactSources = ConcurrentHashMap<ZaakFactSource, AtomicLong>()
    private val totalDeliveryMillis = AtomicLong()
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

    fun summary() = ScreenEventDeliverySummarized(
        eventsPerType = eventsPerType.countsSortedByKey(),
        messagesPerType = messagesPerType.countsSortedByKey(),
        zaakFactsPerSource = zaakFactSources.countsSortedByKey(),
        durationMs = totalDeliveryMillis.get()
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
