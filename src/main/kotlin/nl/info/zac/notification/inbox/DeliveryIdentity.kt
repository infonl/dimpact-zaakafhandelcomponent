/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import nl.info.zac.notification.Notification
import nl.info.zac.util.sha256Hex

const val CLASSIC_NOTIFICATION_SOURCE = "urn:zac:notificaties:klassiek"

/**
 * Identifies one delivery, so that a second delivery of it is recognised. A CloudEvent brings its own `source` and
 * `id`; a classic notification has no id, so a hash of its fields stands in.
 */
data class DeliveryIdentity(val source: String, val messageId: String, val form: NotificationForm)

fun Notification.deliveryIdentity() = DeliveryIdentity(
    source = CLASSIC_NOTIFICATION_SOURCE,
    messageId = sha256Hex(
        channel.name,
        mainResourceUrl.toString(),
        resource.name,
        resourceUrl.toString(),
        action.name,
        creationDateTime.toInstant().toString()
    ),
    form = NotificationForm.KLASSIEK
)
