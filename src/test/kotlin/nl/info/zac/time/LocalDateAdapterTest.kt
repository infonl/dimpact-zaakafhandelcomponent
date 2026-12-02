/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.time

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate

class LocalDateAdapterTest : BehaviorSpec({
    extension(UtcDefaultTimeZone())

    val localDateAdapter = LocalDateAdapter()

    given("a LocalDate") {
        val localDate = LocalDate.of(2024, 3, 11)

        `when`("adapting to JSON") {
            val result = localDateAdapter.adaptToJson(localDate)

            then("it should format it as an ISO date") {
                result shouldBe "2024-03-11"
            }
        }
    }

    given("a blank string") {
        `when`("adapting from JSON") {
            val result = localDateAdapter.adaptFromJson("")

            then("it should return null") {
                result shouldBe null
            }
        }
    }

    given("a JSON null, as Open Zaak sends for a zaak without einddatum") {
        `when`("adapting from JSON") {
            val result = localDateAdapter.adaptFromJson(null)

            then("it returns null instead of failing the read of the zaak") {
                result shouldBe null
            }
        }
    }

    given("a zoned date-time string") {
        `when`("adapting from JSON") {
            val result = localDateAdapter.adaptFromJson("2024-03-11T10:44:00+01:00")

            then("it should return the date of that instant in Europe/Amsterdam") {
                result shouldBe LocalDate.of(2024, 3, 11)
            }
        }
    }

    given("the JVM time zone UTC and a UTC instant of midnight in Europe/Amsterdam, as sent by an old frontend") {
        `when`("adapting from JSON") {
            val result = localDateAdapter.adaptFromJson("2026-07-29T22:00:00.000Z")

            then("it returns the date of that instant in Europe/Amsterdam") {
                result shouldBe LocalDate.of(2026, 7, 30)
            }
        }
    }

    given("a date string without a time") {
        `when`("adapting from JSON") {
            val result = localDateAdapter.adaptFromJson("2026-07-30")

            then("it returns that date") {
                result shouldBe LocalDate.of(2026, 7, 30)
            }
        }
    }

    given("a plain ISO date string") {
        `when`("adapting from JSON") {
            val result = localDateAdapter.adaptFromJson("2024-03-11")

            then("it should parse it directly") {
                result shouldBe LocalDate.of(2024, 3, 11)
            }
        }
    }
})
