/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

import java.util.logging.Level

/**
 * A log event that is written during a unit of work, with its fields as they would be written in a record of its own.
 */
internal class LoggedEvent(
    val eventName: String,
    val level: Level,
    val fields: Map<String, Any?>,
    val throwable: Throwable?
)
