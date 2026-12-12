/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Notification
import java.security.MessageDigest
import java.time.temporal.ChronoUnit
import java.util.HexFormat

/**
 * The form in which Open Notificaties delivered a notification.
 */
enum class NotificationForm {
    KLASSIEK,
    CLOUDEVENT
}

/**
 * Identifies one delivery, so that a second delivery of it is recognised. A CloudEvent brings its own `source` and
 * `id`; a classic notification has no id, so a hash of its fields stands in.
 */
data class DeliveryIdentity(val source: String, val messageId: String, val form: NotificationForm)

const val CLASSIC_NOTIFICATION_SOURCE = "urn:zac:notificaties:klassiek"

fun Notification.deliveryIdentity() = DeliveryIdentity(
    source = CLASSIC_NOTIFICATION_SOURCE,
    messageId = sha256(
        channel.name,
        mainResourceUrl.toString(),
        resource.name,
        resourceUrl.toString(),
        action.name,
        creationDateTime.toInstant().toString()
    ),
    form = NotificationForm.KLASSIEK
)

/**
 * Identifies the change itself, the same for a classic notification and a CloudEvent of it: a CloudEvent has its time
 * in whole seconds and its resource only as an id, so the key has the time cut to the second and the last path segment
 * of each URL.
 */
fun ChangeEvent.changeKey() = sha256(
    channel.name,
    resource.name,
    action.name,
    resourceUrl.lastPathSegment(),
    mainResourceUrl.lastPathSegment(),
    creationDateTime.toInstant().truncatedTo(ChronoUnit.SECONDS).toString()
)

private fun java.net.URI.lastPathSegment() = path.orEmpty().trimEnd('/').substringAfterLast('/')

private fun sha256(vararg parts: String): String =
    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(parts.joinToString("\u0000").toByteArray()))
