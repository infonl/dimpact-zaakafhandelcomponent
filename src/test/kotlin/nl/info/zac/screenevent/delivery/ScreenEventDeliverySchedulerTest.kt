/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.delivery

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.info.zac.log.LogCapture
import nl.info.zac.screenevent.ScreenEventDeliveryStatistics
import nl.info.zac.screenevent.event.ScreenEventType
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.Executor

class ScreenEventDeliverySchedulerTest : BehaviorSpec({
    class Fixture(rejectedAt: Instant = Instant.parse("2026-11-30T09:00:00Z")) {
        val executor = mockk<Executor>()
        val statistics = mockk<ScreenEventDeliveryStatistics>(relaxed = true)
        val resync = mockk<ScreenEventResync>()
        val scheduler = ScreenEventDeliveryScheduler(executor, statistics, resync).also {
            it.clock = Clock.fixed(rejectedAt, ZoneOffset.UTC)
            it.start()
        }
    }

    given("a delivery executor that is full") {
        val fixture = Fixture()
        every { fixture.resync.resyncConnectedBefore(any()) } returns 2
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID())

        `when`("two events are rejected and the resync delay passes") {
            val records = LogCapture(ScreenEventDeliveryScheduler::class).use { logCapture ->
                fixture.scheduler.rejected(event)
                fixture.scheduler.rejected(event)
                fixture.scheduler.resyncAfterRejections()
                fixture.scheduler.resyncAfterRejections()
                logCapture.records
            }
            fixture.scheduler.stop()

            then(
                "the clients that were connected when the events were rejected are made to read everything again, " +
                    "once for both"
            ) {
                verify(exactly = 1) {
                    fixture.resync.resyncConnectedBefore(Instant.parse("2026-11-30T09:00:00Z").plusNanos(1))
                }
                verify(exactly = 2) { fixture.statistics.recordRejected() }
            }

            then("both rejections and the resync are logged") {
                records.map { it.message } shouldBe List(2) {
                    "Screen event delivery executor is full, so the screen event is not sent"
                } + "Delivery executor was full, so every connection is closed to make its client resync"
            }
        }
    }

    given("no rejected event") {
        val fixture = Fixture()

        `when`("a resync after rejections would run") {
            fixture.scheduler.resyncAfterRejections()
            fixture.scheduler.stop()

            then("no client is made to read everything again") {
                verify(exactly = 0) { fixture.resync.resyncConnectedBefore(any()) }
            }
        }
    }
})
