/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.Employee
import nl.info.zac.log.LogEvent
import nl.info.zac.notification.Action

class NotificationEchoExpired(
    val actor: Employee,
    val action: Action,
    val resource: String,
    val ageMs: Long
) : LogEvent(
    "A write got no notification within its lifetime; a later notification about it has the functionele gebruiker " +
        "as actor"
)
