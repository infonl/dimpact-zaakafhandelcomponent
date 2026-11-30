/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.Employee
import nl.info.zac.log.LogEvent

class NotificationEchoExpired(
    val actor: Employee
) : LogEvent(
    "A write got no notification within the window; its notification has the functionele gebruiker as actor"
)
