/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.database.flyway.log

import nl.info.zac.log.LogEvent
import nl.info.zac.log.Outcome

class DatabaseMigrationCompleted(
    val previousVersion: String?,
    val previousDescription: String?,
    val currentVersion: String?,
    val outcome: Outcome,
    val durationMs: Long
) : LogEvent("Migration of the ZAC database completed")
