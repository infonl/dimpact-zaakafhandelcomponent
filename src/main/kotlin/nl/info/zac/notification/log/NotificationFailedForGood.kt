/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import java.net.URI

/**
 * A received notification that is not tried again, because a handler failed on every attempt. A beheerder can have
 * it handled again through the admin endpoints, and a redelivery from Open Notificaties handles its failed handlers
 * again too.
 */
@Suppress("LongParameterList")
class NotificationFailedForGood(
    val receivedNotificationId: Long,
    val channel: Channel,
    val resource: Resource,
    val resourceUrl: URI,
    val action: Action,
    val attempts: Int,
    val failedHandlers: List<String>
) : LogEvent("Received notification failed for good")
