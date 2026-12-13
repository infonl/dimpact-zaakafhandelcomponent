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
 * A handler found that the resource of a change event no longer exists, because it was deleted before ZAC handled the
 * change. The handler counts as succeeded, because a retry cannot help.
 */
class ChangeEventResourceGone(
    val handler: String,
    val channel: Channel,
    val resource: Resource,
    val resourceUrl: URI,
    val action: Action
) : LogEvent("Resource of a notification no longer exists, handler skipped")
