/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.time

import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle

/**
 * The Notificaties API allows any `date-time` for `aanmaakdatum`, so producers differ in the number of fraction digits
 * and in the form of the offset.
 */
private val NOTIFICATION_DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
    .parseCaseInsensitive()
    .append(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    .appendPattern("[XXXXX][XXXX][X]")
    .optionalStart()
    .appendLiteral('[')
    .parseCaseSensitive()
    .appendZoneRegionId()
    .appendLiteral(']')
    .toFormatter()
    .withResolverStyle(ResolverStyle.STRICT)

/**
 * Reads an ISO 8601 date-time with an offset or `Z`, with 0 to 9 fraction digits and an extended, basic or hour-only
 * offset, and throws a [java.time.format.DateTimeParseException] for anything else, also for a date-time without an
 * offset.
 */
fun String.toNotificationDateTime(): ZonedDateTime =
    OffsetDateTime.parse(this, NOTIFICATION_DATE_TIME_FORMATTER).toZonedDateTime()
