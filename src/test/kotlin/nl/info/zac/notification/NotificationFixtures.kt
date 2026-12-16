/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.notification

import nl.info.zac.time.ZacTime
import java.net.URI
import java.time.ZonedDateTime
import java.util.UUID

@Suppress("LongParameterList")
fun createNotificatie(
    channel: Channel = Channel.OBJECTEN,
    creationDateTime: ZonedDateTime = ZacTime.now(),
    properties: MutableMap<String, String> = mutableMapOf(
        "objectType" to "https://example.com/fakeproducttype/${UUID.randomUUID()}"
    ),
    resource: Resource = Resource.OBJECT,
    action: Action = Action.CREATE,
    resourceUrl: URI = URI("https://example.com/fakeresourceurl"),
    mainResourceUrl: URI = resourceUrl
) = Notification(
    channel = channel,
    creationDateTime = creationDateTime,
    properties = properties,
    resource = resource,
    action = action,
    resourceUrl = resourceUrl,
    mainResourceUrl = mainResourceUrl
)

@Suppress("LongParameterList")
fun createChangeEvent(
    channel: Channel = Channel.ZAKEN,
    resource: Resource = Resource.ZAAK,
    action: Action = Action.UPDATE,
    resourceUrl: URI = URI("https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}"),
    mainResourceUrl: URI = resourceUrl,
    creationDateTime: ZonedDateTime = ZacTime.now(),
    properties: Map<String, String> = emptyMap()
) = ChangeEvent(
    channel = channel,
    mainResourceUrl = mainResourceUrl,
    resource = resource,
    resourceUrl = resourceUrl,
    action = action,
    creationDateTime = creationDateTime,
    properties = properties
)
