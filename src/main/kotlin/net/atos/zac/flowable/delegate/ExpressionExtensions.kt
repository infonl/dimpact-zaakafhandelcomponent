/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package net.atos.zac.flowable.delegate

import nl.info.zac.time.ZacTime
import org.flowable.common.engine.api.delegate.Expression
import org.flowable.engine.delegate.DelegateExecution
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException
import java.util.Date

fun Expression.resolveValueAsString(execution: DelegateExecution) =
    this.getValue(execution) as String

fun Expression.resolveValueAsLong(execution: DelegateExecution): Long =
    this.getValue(execution).let {
        when (it) {
            is BigDecimal -> it.toLong()
            is String -> it.toLong()
            else -> it as Long
        }
    }

fun Expression.resolveValueAsBoolean(execution: DelegateExecution): Boolean =
    this.getValue(execution) as Boolean

fun Expression.resolveValueAsInt(execution: DelegateExecution): Int =
    this.getValue(execution).let {
        when (it) {
            is BigDecimal -> it.toInt()
            is String -> it.toInt()
            else -> it as Int
        }
    }

fun Expression.resolveValueAsZonedDateTime(execution: DelegateExecution): ZonedDateTime =
    ZonedDateTime.parse(this.getValue(execution) as String)

fun Expression.resolveValueAsLocalDate(execution: DelegateExecution): LocalDate =
    this.resolveValueAsZonedDateTime(execution).toLocalDate()


fun Expression.resolveValueAsOptionalLocalDate(execution: DelegateExecution): LocalDate? =
    when (val value = this.getValue(execution)) {
        null -> null
        is LocalDate -> value
        is Date -> Instant.ofEpochMilli(value.time).atZone(ZacTime.ZONE).toLocalDate()
        is String -> value.trim().takeIf { it.isNotEmpty() }?.let(::parseIsoDateOrDateTime)
        else -> throw IllegalArgumentException(
            "Value of type '${value::class.qualifiedName}' cannot be converted to a date"
        )
    }

private fun parseIsoDateOrDateTime(value: String): LocalDate =
    try {
        LocalDate.parse(value)
    } catch (_: DateTimeParseException) {
        ZonedDateTime.parse(value).withZoneSameInstant(ZacTime.ZONE).toLocalDate()
    }
