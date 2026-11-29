/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.string.shouldContain
import nl.info.zac.websocket.event.ScreenEventType
import java.time.Duration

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
                summary shouldContain "events [ZAAK=2]"
                summary shouldContain "messages [ZAAK=5]"
                summary shouldContain "zaak facts [REMEMBERED=1, OPEN_ZAAK=1]"
                summary shouldContain "total delivery time 12 ms"
            }
        }
    }
})
