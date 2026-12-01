/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.Employee
import nl.info.zac.log.LogEvent
import nl.info.zac.notification.Action

class NotificationEchoEvicted(
    val actor: Employee,
    val action: Action,
    val resource: String,
    val ageMs: Long
) : LogEvent(
    "The oldest recorded write was dropped to keep the number of recorded writes bounded; its notification has the " +
        "functionele gebruiker as actor"
)
