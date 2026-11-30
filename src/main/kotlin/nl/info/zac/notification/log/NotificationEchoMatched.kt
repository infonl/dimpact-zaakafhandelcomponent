/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent
import nl.info.zac.notification.Action

class NotificationEchoMatched(
    val action: Action,
    val resource: String,
    val durationMs: Long
) : LogEvent("Notification matched a write")
