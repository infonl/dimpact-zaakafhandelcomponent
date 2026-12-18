/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import nl.info.client.zgw.util.extractUuid
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.inbox.DeliveryIdentity
import nl.info.zac.notification.inbox.changeKey
import java.net.URI

sealed interface NotificationReadResult {
    /**
     * A notification to store, with the [changeKey] that pairs it with its twin in the other form, and the names of
     * the fields that gave its resource URL and its main resource URL.
     */
    data class Valid(
        val identity: DeliveryIdentity,
        val changeEvent: ChangeEvent,
        val changeKey: String = changeEvent.changeKey(),
        val resourceUrlField: String = "resourceUrl",
        val mainResourceUrlField: String = "hoofdObject"
    ) : NotificationReadResult {
        /**
         * The handlers of ZAC find a resource by the UUID at the end of its URL, as the ZGW APIs and the Objects API
         * build it, so a notification that a handler applies to cannot be handled without it.
         */
        fun urlsWithoutUuid(): List<InvalidParam> =
            listOf(resourceUrlField to changeEvent.resourceUrl, mainResourceUrlField to changeEvent.mainResourceUrl)
                .filterNot { (_, url) -> url.endsInUuid() }
                .map { (field, _) -> field }
                .distinct()
                .map { InvalidParam(it, InvalidParamCode.INVALID, "Ensure the last segment of the path of this URL is a UUID.") }
    }

    data class Invalid(val invalidParams: List<InvalidParam>) : NotificationReadResult

    /**
     * A valid notification that ZAC does not handle: its kanaal, resource or actie is not known to ZAC, or it is a
     * CloudEvent whose resource URL ZAC cannot derive. The reason is logged.
     */
    data object NotHandled : NotificationReadResult

    /**
     * The notification of kanaal `test` that Open Notificaties sends to check the callback URL of an abonnement.
     */
    data object TestNotification : NotificationReadResult
}

private fun URI.endsInUuid() =
    path != null &&
        try {
            extractUuid()
            true
        } catch (_: IllegalArgumentException) {
            false
        }
