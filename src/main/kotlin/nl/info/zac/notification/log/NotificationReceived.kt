/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.inbox.NotificationForm
import nl.info.zac.notification.inbox.StoreOutcome
import java.net.URI
import java.time.ZonedDateTime

@Suppress("LongParameterList")
class NotificationReceived(
    val form: NotificationForm,
    val channel: Channel,
    val mainResourceUrl: URI,
    val resource: Resource,
    val resourceUrl: URI,
    val action: Action,
    val creationDateTime: ZonedDateTime,
    val storeOutcome: StoreOutcome
) : LogEvent("Received notification")
