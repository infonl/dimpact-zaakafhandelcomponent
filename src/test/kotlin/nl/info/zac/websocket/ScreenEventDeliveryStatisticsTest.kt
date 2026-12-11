/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.log.LogCapture
import nl.info.zac.websocket.event.ScreenEventType
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class ScreenEventDeliveryStatisticsTest : BehaviorSpec({
    given("two delivered events and the sources of their zaak facts") {
        val statistics = ScreenEventDeliveryStatistics()
        statistics.recordZaakFacts(ZaakFactSource.OPEN_ZAAK)
        statistics.recordZaakFacts(ZaakFactSource.REMEMBERED)
        statistics.recordDelivery(ScreenEventType.ZAAK, 3, Duration.ofMillis(5))
        statistics.recordDelivery(ScreenEventType.ZAAK, 2, Duration.ofMillis(7))

        `when`("the summary is read") {
            val summary = statistics.summary()

            then("it counts the events, messages, sources and time") {
                summary.eventsPerType shouldBe mapOf(ScreenEventType.ZAAK to 2L)
                summary.messagesPerType shouldBe mapOf(ScreenEventType.ZAAK to 5L)
                summary.zaakFactsPerSource shouldBe mapOf(ZaakFactSource.REMEMBERED to 1L, ZaakFactSource.OPEN_ZAAK to 1L)
                summary.durationMs shouldBe 12L
            }
        }
    }

    given("a delivery and, once the summary interval has passed, another delivery") {
        val start = Instant.parse("2026-11-30T09:00:00Z")
        val statistics = ScreenEventDeliveryStatistics()
        statistics.clock = Clock.fixed(start, ZoneOffset.UTC)
        statistics.recordDelivery(ScreenEventType.TAAK, 1, Duration.ofMillis(3))
        statistics.clock = Clock.fixed(start.plus(ScreenEventDeliveryStatistics.SUMMARY_INTERVAL), ZoneOffset.UTC)

        `when`("the second delivery is recorded") {
            val records = LogCapture(ScreenEventDeliveryStatistics::class).use { logCapture ->
                statistics.recordDelivery(ScreenEventType.TAAK, 2, Duration.ofMillis(4))
                logCapture.records
            }

            then("one summary is logged with the counts per type and the total time") {
                with(records.single()) {
                    message shouldBe "Routed screen event delivery since start"
                    fields["eventsPerType"] shouldBe mapOf("TAAK" to 2L)
                    fields["messagesPerType"] shouldBe mapOf("TAAK" to 3L)
                    fields["durationMs"] shouldBe 7L
                }
            }
        }
    }

    given("two queued deliveries of which one finished, a rejected event, a coalesced event, a retry and a resync") {
        val statistics = ScreenEventDeliveryStatistics()
        statistics.recordDeliveryQueued()
        statistics.recordDeliveryQueued()
        statistics.recordDeliveryFinished()
        statistics.recordRejected()
        statistics.recordCoalesced()
        statistics.recordRetry()
        statistics.recordResync()

        `when`("the summary is read") {
            val summary = statistics.summary()

            then("it shows how far delivery lags behind and what it dropped, retried or resynced") {
                summary.pendingDeliveries shouldBe 1L
                summary.maxPendingDeliveries shouldBe 2L
                summary.rejectedEvents shouldBe 1L
                summary.coalescedEvents shouldBe 1L
                summary.retriedDeliveries shouldBe 1L
                summary.resyncs shouldBe 1L
            }
        }
    }
})
