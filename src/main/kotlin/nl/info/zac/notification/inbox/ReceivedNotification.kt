/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import nl.info.zac.notification.ChangeEvent
import java.time.ZonedDateTime

data class ReceivedNotification(
    val id: Long,
    val changeEvent: ChangeEvent,
    val form: NotificationForm,
    val status: ReceivedNotificationStatus,
    val attempts: Int,
    val receivedAt: ZonedDateTime,
    val lastAttemptAt: ZonedDateTime?,
    val handlers: List<HandlerState>
)
