/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.delivery

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import java.time.Duration
import java.util.UUID

class InMemoryScreenEventCoalescerTest : BehaviorSpec({
    class Fixture {
        val scheduler = mockk<ScreenEventDeliveryScheduler>()
        val statistics = mockk<ScreenEventDeliveryStatistics>(relaxed = true)
        val coalescer = InMemoryScreenEventCoalescer(scheduler, statistics)
        val delivered = mutableListOf<ScreenEvent>()
        val windowEnds = mutableListOf<() -> Unit>()

        init {
            val delay = slot<Duration>()
            val step = slot<() -> Unit>()
            every { scheduler.runLater(any(), capture(delay), capture(step)) } answers {
                delay.captured shouldBe InMemoryScreenEventCoalescer.COALESCING_WINDOW
                windowEnds += step.captured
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
})
