/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import java.time.Instant
import java.time.format.DateTimeParseException

class NotificationDateTimeTest : BehaviorSpec({
    given("an aanmaakdatum in one of the ISO 8601 date-time forms that producers send") {
        data class TestCase(val aanmaakdatum: String, val expectedInstant: String)

        withData(
            nameFn = { "'${it.aanmaakdatum}' is read as ${it.expectedInstant}" },
            listOf(
                TestCase("2026-12-12T10:00:00Z", "2026-12-12T10:00:00Z"),
                TestCase("2026-12-12T10:00Z", "2026-12-12T10:00:00Z"),
                TestCase("2026-12-12T11:00:00.123+01:00", "2026-12-12T10:00:00.123Z"),
                TestCase("2026-12-12T10:00:00.123456Z", "2026-12-12T10:00:00.123456Z"),
                TestCase("2026-12-12T10:00:00.123456789Z", "2026-12-12T10:00:00.123456789Z"),
                TestCase("2026-12-12T11:00:00+0100", "2026-12-12T10:00:00Z"),
                TestCase("2026-12-12T11:00:00+01", "2026-12-12T10:00:00Z"),
                TestCase("2026-12-12t10:00:00z", "2026-12-12T10:00:00Z"),
                TestCase("2026-12-12T11:00:00+01:00[Europe/Amsterdam]", "2026-12-12T10:00:00Z")
            )
        ) { (aanmaakdatum, expectedInstant) ->
            aanmaakdatum.toNotificationDateTime().toInstant() shouldBe Instant.parse(expectedInstant)
        }
    }

    given("an aanmaakdatum that does not name a moment in time") {
        withData(
            nameFn = { "'$it' is refused" },
            listOf("2026-12-12T10:00:00", "2026-12-12 10:00:00Z", "2026-12-12", "fakeDateTime")
        ) { aanmaakdatum ->
            shouldThrow<DateTimeParseException> { aanmaakdatum.toNotificationDateTime() }
        }
    }
})
