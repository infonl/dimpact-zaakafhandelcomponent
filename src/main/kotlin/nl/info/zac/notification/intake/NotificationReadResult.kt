/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.inbox.DeliveryIdentity

sealed interface NotificationReadResult {
    data class Valid(val identity: DeliveryIdentity, val changeEvent: ChangeEvent) : NotificationReadResult

    data class Invalid(val invalidParams: List<InvalidParam>) : NotificationReadResult

    /**
     * A valid notification with a kanaal, resource or actie that ZAC does not know; the code is logged.
     */
    data object UnknownCode : NotificationReadResult

    /**
     * The notification of kanaal `test` that Open Notificaties sends to check the callback URL of an abonnement.
     */
    data object TestNotification : NotificationReadResult
}
