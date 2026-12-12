/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.json.bind.annotation.JsonbProperty
import jakarta.json.bind.annotation.JsonbTransient
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.net.URI
import java.time.ZonedDateTime

/**
 * Notification as defined by the [ZGW Notificatie API](https://vng-realisatie.github.io/gemma-zaken/standaard/notificaties).
 */
@NoArgConstructor
@AllOpen
data class Notification(
    @set:JsonbProperty("kanaal")
    var channel: Channel,

    @set:JsonbProperty("hoofdObject")
    var mainResourceUrl: URI,

    @set:JsonbProperty("resource")
    var resource: Resource,

    @set:JsonbProperty("resourceUrl")
    var resourceUrl: URI,

    @set:JsonbProperty("actie")
    var action: Action,

    @set:JsonbProperty("aanmaakdatum")
    var creationDateTime: ZonedDateTime,

    @set:JsonbProperty("kenmerken")
    var properties: MutableMap<String, String>? = null
) {
    /**
     * JSON-B leaves a field that is missing `null` despite its type.
     */
    @JsonbTransient
    fun hasRequiredFields() =
        listOf<Any?>(channel, mainResourceUrl, resource, resourceUrl, action, creationDateTime).none { it == null }

    @JsonbTransient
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
