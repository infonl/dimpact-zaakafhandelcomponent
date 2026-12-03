/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

import kotlin.reflect.KClass

/**
 * Runs [block], which runs one unit of work, with every level enabled for the logger of [eventLoggerClass], and
 * returns the records of the units of work that it writes.
 */
fun captureUnitOfWorkRecords(eventLoggerClass: KClass<*>, block: () -> Unit): List<CapturedLogRecord> =
    LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
        LogCapture(eventLoggerClass).use { block() }
        unitOfWorkLogCapture.records.toList()
    }

/**
 * The fields of the one event named [eventName] in this record of a unit of work.
 */
@Suppress("UNCHECKED_CAST")
fun CapturedLogRecord.eventFields(eventName: String): Map<String, Any?> =
    (fields[eventName] as? Map<String, Any?>).orEmpty()
