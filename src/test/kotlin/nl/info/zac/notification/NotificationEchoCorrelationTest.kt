/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class NotificationEchoCorrelationTest : BehaviorSpec({
    val start = Instant.parse("2026-11-29T12:00:00Z")
    val rolUuid = "6a7d5c7e-2f43-4f8e-9d0a-3c1b2e4f5a6b"

    fun correlationAt(instant: Instant) = NotificationEchoCorrelation().apply {
        clock = Clock.fixed(instant, ZoneOffset.UTC)
    }

    given("a write of a rol by Anna that ZAC sent to Open Zaak under its internal address") {
        val correlation = correlationAt(start)
        correlation.recordWrite(URI("https://openzaak.internal/zaken/api/v1/rollen/$rolUuid"), Action.UPDATE, "anna")

        `when`("the notification names the rol under its external address 3 seconds later") {
            correlation.clock = Clock.fixed(start.plusSeconds(3), ZoneOffset.UTC)
            val actor = correlation.matchNotification(URI("https://openzaak.example.com/zaken/api/v1/rollen/$rolUuid"), Action.UPDATE)

            then("the notification gets Anna as actor") {
                actor shouldBe "anna"
            }

            and("a second notification for the same write gets no actor, because a write matches once") {
                correlation.matchNotification(URI("https://openzaak.example.com/zaken/api/v1/rollen/$rolUuid"), Action.UPDATE)
                    .shouldBeNull()
            }
        }
    }

    given("a write whose notification comes after 15 seconds") {
        val correlation = correlationAt(start)
        correlation.recordWrite(URI("https://openzaak.internal/zaken/api/v1/rollen/$rolUuid"), Action.UPDATE, "anna")

        `when`("the notification arrives 16 seconds later") {
            correlation.clock = Clock.fixed(start.plusSeconds(16), ZoneOffset.UTC)
            val actor = correlation.matchNotification(URI("https://openzaak.internal/zaken/api/v1/rollen/$rolUuid"), Action.UPDATE)

            then("it gets no actor, as before this correlation existed") {
                actor.shouldBeNull()
            }
        }
    }

    given("writes to the same zaak by Anna and then by Bram") {
        val correlation = correlationAt(start)
        val zaakUrl = URI("https://openzaak.internal/zaken/api/v1/zaken/$rolUuid")
        correlation.recordWrite(zaakUrl, Action.UPDATE, "anna")
        correlation.recordWrite(zaakUrl, Action.UPDATE, "bram")

        `when`("their two notifications arrive") {
            val actors = listOf(
                correlation.matchNotification(zaakUrl, Action.UPDATE),
                correlation.matchNotification(zaakUrl, Action.UPDATE)
            )

            then("the first gets Anna and the second Bram, so neither change is attributed to the other") {
                actors shouldBe listOf("anna", "bram")
            }
        }
    }

    given("a write with another action on the same resource") {
        val correlation = correlationAt(start)
        correlation.recordWrite(URI("https://openzaak.internal/zaken/api/v1/rollen/$rolUuid"), Action.UPDATE, "anna")

        `when`("a delete notification for the resource arrives") {
            val actor = correlation.matchNotification(URI("https://openzaak.internal/zaken/api/v1/rollen/$rolUuid"), Action.DELETE)

            then("it gets no actor") {
                actor.shouldBeNull()
            }
        }
    }
})
