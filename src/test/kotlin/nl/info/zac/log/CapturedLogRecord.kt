/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

import java.util.logging.Level

class CapturedLogRecord(
    val level: Level,
    val message: String?,
    val thrown: Throwable?,
    val fields: Map<String, Any?>
) {
    fun containsAnywhere(text: String) =
        message.orEmpty().contains(text) ||
            fields.values.any { it.toString().contains(text) } ||
            thrown?.stackTraceToString().orEmpty().contains(text)
}
