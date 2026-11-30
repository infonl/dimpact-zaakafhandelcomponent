/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.task.log

import nl.info.zac.log.LogEvent
import nl.info.zac.log.Outcome

class TakenAssigned(
    val taskCount: Int,
    val assignedCount: Int,
    val screenEventResourceId: String?,
    val outcome: Outcome,
    val durationMs: Long
) : LogEvent("Assigned tasks")
