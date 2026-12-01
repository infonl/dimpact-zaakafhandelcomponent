/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.event

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import nl.info.zac.event.Opcode
import nl.info.zac.log.LogCapture
import nl.info.zac.screenevent.delivery.RoutedScreenEventDelivery

class ScreenEventObserverTest : BehaviorSpec({
    val routedScreenEventDelivery = mockk<RoutedScreenEventDelivery>()
    val screenEventObserver = ScreenEventObserver(routedScreenEventDelivery)

    given("a screen event") {
        val screenEvent = createScreenEvent()
        every { routedScreenEventDelivery.deliver(screenEvent) } just runs

        `when`("the event is fired") {
            screenEventObserver.onFire(screenEvent)

            then("it is delivered to the connections that may read it") {
                verify(exactly = 1) { routedScreenEventDelivery.deliver(screenEvent) }
            }
        }
    }

    given("a screen event for the signaleringen of an employee, whose object ID is the username") {
        val screenEvent = createScreenEvent(
            opcode = Opcode.UPDATED,
            screenEventType = ScreenEventType.SIGNALERINGEN,
            screenEventId = createScreenEventId(resource = "fakeSignaleringenUsername")
        )
        every { routedScreenEventDelivery.deliver(screenEvent) } just runs

        `when`("the event is fired") {
            val records = LogCapture(ScreenEventObserver::class).use { logCapture ->
                screenEventObserver.onFire(screenEvent)
                logCapture.records
            }

            then("the event is logged with its opcode and type, but not with the username in its ID") {
                with(records.single()) {
                    message shouldBe "Received screen event"
                    mdc["opcode"] shouldBe "UPDATED"
                    mdc["screenEventType"] shouldBe "SIGNALERINGEN"
                    containsAnywhere("fakeSignaleringenUsername") shouldBe false
                }
            }
        }
    }

    given("a screen event whose delivery fails") {
        val screenEvent = createScreenEvent(screenEventType = ScreenEventType.TAAK)
        every { routedScreenEventDelivery.deliver(screenEvent) } throws IllegalStateException("fakeMessage")

        `when`("the event is fired") {
            screenEventObserver.onFire(screenEvent)

            then("the failure is caught, so the asynchronous observer does not end") {
                verify(exactly = 1) { routedScreenEventDelivery.deliver(screenEvent) }
            }
        }
    }
})
