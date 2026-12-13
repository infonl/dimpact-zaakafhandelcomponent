/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import nl.info.zac.notification.ChangeEvent
import nl.info.zac.util.sha256Hex
import java.net.URI
import java.time.temporal.ChronoUnit

/**
 * Identifies the change itself, the same for a classic notification and a CloudEvent of it: a CloudEvent has its time
 * in whole seconds and its resource only as an id, so the key has the time cut to the second and the last path segment
 * of each URL.
 */
fun ChangeEvent.changeKey() = sha256Hex(
    channel.name,
    resource.name,
    action.name,
    resourceUrl.lastPathSegment(),
    mainResourceUrl.lastPathSegment(),
    creationDateTime.toInstant().truncatedTo(ChronoUnit.SECONDS).toString()
)

/**
 * A change key that no other delivery has, for a delivery whose time of change is not known: it is never paired as a
 * twin.
 */
fun DeliveryIdentity.unpairedChangeKey() = sha256Hex("unpaired", source, messageId)

private fun URI.lastPathSegment() = path.orEmpty().trimEnd('/').substringAfterLast('/')
