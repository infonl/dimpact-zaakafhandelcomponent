/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.logfilter

import org.jboss.logmanager.ExtLogRecord
import java.util.logging.Level

/**
 * A log record of ZAC with its [fields], which [ZacJsonFormatter] writes at the top of the JSON line, without the MDC.
 * A value is a text, a number, a boolean, `null`, a list of values, or a map of names to values, which the formatter
 * writes as a JSON object.
 *
 * WildFly passes a record that is an [ExtLogRecord] to its handlers as it is, so the fields reach the filter and the
 * formatter. This class is in the `nl.info.zac.logfilter` module, so that ZAC, the filter and the formatter load the
 * same class.
 */
class ZacLogRecord(
    level: Level,
    message: String,
    loggerName: String,
    @Volatile var fields: Map<String, Any?>
) : ExtLogRecord(level, message, FormatStyle.NO_FORMAT, ZacLogRecord::class.java.name) {
    init {
        this.loggerName = loggerName
    }
}
