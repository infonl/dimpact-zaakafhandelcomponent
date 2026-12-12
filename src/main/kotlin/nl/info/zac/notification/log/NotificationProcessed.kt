/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.inbox.ReceivedNotificationStatus
import java.net.URI

@Suppress("LongParameterList")
class NotificationProcessed(
    val receivedNotificationId: Long,
    val channel: Channel,
    val resource: Resource,
    val resourceUrl: URI,
    val action: Action,
    val attempt: Int,
    val status: ReceivedNotificationStatus,
    val failedHandlers: List<String>
) : LogEvent("Processed received notification")
