/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.delivery

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import nl.info.zac.screenevent.ScreenEventDeliveryStatistics
import nl.info.zac.screenevent.audience.ScreenEventAudience
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.event.ScreenEventType
import java.time.Duration
import java.util.UUID

class InMemoryScreenEventCoalescerTest : BehaviorSpec({
    class Fixture {
        val scheduler = mockk<ScreenEventDeliveryScheduler>()
        val statistics = mockk<ScreenEventDeliveryStatistics>(relaxed = true)
        val coalescer = InMemoryScreenEventCoalescer(scheduler, statistics)
        val delivered = mutableListOf<ScreenEvent>()
        val windowEnds = mutableListOf<() -> Unit>()
        val rejectedWindowEnds = mutableListOf<() -> Unit>()

        init {
            val delay = slot<Duration>()
            val step = slot<() -> Unit>()
            val rejected = slot<() -> Unit>()
            every {
                scheduler.runLater(event = any(), delay = capture(delay), step = capture(step), rejected = capture(rejected))
            } answers {
                delay.captured shouldBe InMemoryScreenEventCoalescer.COALESCING_WINDOW
                windowEnds += step.captured
                rejectedWindowEnds += rejected.captured
            }
        }

        fun coalesce(event: ScreenEvent) = coalescer.coalesce(event) { delivered += it }

        fun endWindows() {
            while (windowEnds.isNotEmpty()) windowEnds.removeAt(0)()
        }
    }

    fun zaakUpdated(zaakUuid: UUID, actorUsername: String = "fakeActorUsername") =
        ScreenEventType.ZAAK.updated(zaakUuid).apply { this.actorUsername = actorUsername }

    given("three identical zaak events within one window, as ending a zaak gives") {
        val fixture = Fixture()
        val zaakUuid = UUID.randomUUID()
        val first = zaakUpdated(zaakUuid)
        val second = zaakUpdated(zaakUuid)
        val third = zaakUpdated(zaakUuid)

        `when`("they are coalesced and the window ends") {
            fixture.coalesce(first)
            fixture.coalesce(second)
            fixture.coalesce(third)
            val deliveredWithinWindow = fixture.delivered.toList()
            fixture.endWindows()

            then("the first is delivered at once") {
                deliveredWithinWindow.single() shouldBe first
            }

            then(
                "the last is delivered once at the end of the window, so a client that read the data on the first " +
                    "still reads the changes the others report"
            ) {
                fixture.delivered.size shouldBe 2
                (fixture.delivered[1] === third) shouldBe true
            }

            then("the event in between is counted as coalesced") {
                verify(exactly = 1) { fixture.statistics.recordCoalesced() }
            }
        }
    }

    given("two zaak events of different actors within one window") {
        val fixture = Fixture()
        val zaakUuid = UUID.randomUUID()

        `when`("they are coalesced") {
            fixture.coalesce(zaakUpdated(zaakUuid, "fakeActorUsername"))
            fixture.coalesce(zaakUpdated(zaakUuid, "fakeOtherActorUsername"))

            then("both are delivered at once, because each recipient must learn whether it caused the change") {
                fixture.delivered.size shouldBe 2
            }
        }
    }

    given("a single zaak event") {
        val fixture = Fixture()

        `when`("it is coalesced and the window ends") {
            fixture.coalesce(zaakUpdated(UUID.randomUUID()))
            fixture.endWindows()

            then("it is delivered once") {
                fixture.delivered.size shouldBe 1
            }
        }
    }

    given("a window whose end the full delivery executor rejects") {
        val fixture = Fixture()
        val zaakUuid = UUID.randomUUID()
        fixture.coalesce(zaakUpdated(zaakUuid))
        fixture.coalesce(zaakUpdated(zaakUuid))

        `when`("the rejection is handled and an identical event comes after it") {
            fixture.rejectedWindowEnds.single()()
            val next = zaakUpdated(zaakUuid)
            fixture.coalesce(next)

            then("the window is closed, so that the next event is delivered at once and not held back forever") {
                fixture.delivered.last() shouldBe next
                fixture.delivered.size shouldBe 2
            }
        }
    }

    given("two search index events within one window for different readers") {
        val fixture = Fixture()
        val first = ScreenEventType.ZOEKINDEX.updated("ZAAK").apply {
            audience = ScreenEventAudience.User("fakeFirstUsername")
        }
        val second = ScreenEventType.ZOEKINDEX.updated("ZAAK").apply {
            audience = ScreenEventAudience.User("fakeSecondUsername")
        }

        `when`("they are coalesced") {
            fixture.coalesce(first)
            fixture.coalesce(second)

            then("both are delivered at once, so that the readers of each refresh their lists") {
                fixture.delivered shouldBe listOf(first, second)
            }
        }
    }
})
