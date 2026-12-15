/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.time

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import java.time.Instant
import java.time.format.DateTimeParseException

class NotificationDateTimeTest : BehaviorSpec({
    mapOf(
        "2026-12-12T10:00:00Z" to "2026-12-12T10:00:00Z",
        "2026-12-12T10:00Z" to "2026-12-12T10:00:00Z",
        "2026-12-12T11:00:00.123+01:00" to "2026-12-12T10:00:00.123Z",
        "2026-12-12T10:00:00.123456Z" to "2026-12-12T10:00:00.123456Z",
        "2026-12-12T10:00:00.123456789Z" to "2026-12-12T10:00:00.123456789Z",
        "2026-12-12T11:00:00+0100" to "2026-12-12T10:00:00Z",
        "2026-12-12T11:00:00+01" to "2026-12-12T10:00:00Z",
        "2026-12-12t10:00:00z" to "2026-12-12T10:00:00Z",
        "2026-12-12T11:00:00+01:00[Europe/Amsterdam]" to "2026-12-12T10:00:00Z"
    ).forEach { (aanmaakdatum, expectedInstant) ->
        given("the aanmaakdatum '$aanmaakdatum' in one of the ISO 8601 date-time forms that producers send") {
            `when`("it is read as a notification date-time") {
                val notificationDateTime = aanmaakdatum.toNotificationDateTime()

                then("it is the moment $expectedInstant") {
                    notificationDateTime.toInstant() shouldBe Instant.parse(expectedInstant)
                }
            }
        }
    }

    listOf(
        "2026-12-12T10:00:00",
        "2026-12-12 10:00:00Z",
        "2026-12-12",
        "fakeDateTime",
        "2026-02-30T10:00:00Z"
    ).forEach { aanmaakdatum ->
        given("the aanmaakdatum '$aanmaakdatum', which does not name a moment in time") {
            `when`("it is read as a notification date-time") {
                val exception = shouldThrow<DateTimeParseException> { aanmaakdatum.toNotificationDateTime() }

                then("it is refused with a message that names the value") {
                    exception.message shouldStartWith "Text '$aanmaakdatum' could not be parsed"
                }
            }
        }
    }
})
