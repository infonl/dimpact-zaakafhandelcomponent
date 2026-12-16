/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import java.net.URI
import java.time.ZonedDateTime

/**
 * A change in another system that ZAC handles, independent of whether it arrived as a classic notification or as a
 * CloudEvent.
 */
data class ChangeEvent(
    val channel: Channel,
    val mainResourceUrl: URI,
    val resource: Resource,
    val resourceUrl: URI,
    val action: Action,
    val creationDateTime: ZonedDateTime,
    val properties: Map<String, String> = emptyMap()
) {
    fun resourceInfo() = ResourceInfo(resource, resourceUrl, action)

    fun mainResourceType() = channel.resourceType

    /**
     * A change of a sub-resource, such as a status, is an update of its main resource.
     */
    fun mainResourceInfo() = ResourceInfo(
        mainResourceType(),
        mainResourceUrl,
        if (mainResourceType() == resource && mainResourceUrl == resourceUrl) action else Action.UPDATE
    )

    fun isOf(channel: Channel, resource: Resource, action: Action) =
        this.channel == channel && this.resource == resource && this.action == action
}
