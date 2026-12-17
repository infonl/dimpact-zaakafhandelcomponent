/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.net.URI
import java.time.ZonedDateTime

/**
 * Classic notification as defined by the [ZGW Notificatie API](https://vng-realisatie.github.io/gemma-zaken/standaard/notificaties),
 * read from the generated `Notificatie` of the consumer OAS.
 */
@NoArgConstructor
@AllOpen
data class Notification(
    var channel: Channel,
    var mainResourceUrl: URI,
    var resource: Resource,
    var resourceUrl: URI,
    var action: Action,
    var creationDateTime: ZonedDateTime,
    var properties: MutableMap<String, String>? = null
) {
    fun toChangeEvent() = ChangeEvent(
        channel = channel,
        mainResourceUrl = mainResourceUrl,
        resource = resource,
        resourceUrl = resourceUrl,
        action = action,
        creationDateTime = creationDateTime,
        properties = properties.orEmpty()
    )
}
