/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.inbox.DeliveryIdentity
import nl.info.zac.notification.inbox.changeKey

sealed interface NotificationReadResult {
    /**
     * A notification to store, with the [changeKey] that pairs it with its twin in the other form.
     */
    data class Valid(
        val identity: DeliveryIdentity,
        val changeEvent: ChangeEvent,
        val changeKey: String = changeEvent.changeKey()
    ) : NotificationReadResult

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
