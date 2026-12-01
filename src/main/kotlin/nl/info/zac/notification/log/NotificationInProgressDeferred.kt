/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import java.net.URI

class NotificationInProgressDeferred(
    val channel: Channel,
    val resourceUrl: URI,
    val action: Action
) : LogEvent("Asked Open Notificaties to deliver a notification again that is still being handled")
