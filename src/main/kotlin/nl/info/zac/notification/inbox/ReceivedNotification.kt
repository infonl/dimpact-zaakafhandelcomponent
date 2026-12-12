/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.handler.ChangeEventHandlerName
import java.time.ZonedDateTime

enum class ReceivedNotificationStatus {
    TE_VERWERKEN,
    VERWERKT,
    MISLUKT,
    TWEELING
}

enum class HandlerStatus {
    TE_VERWERKEN,
    GESLAAGD,
    MISLUKT
}

data class HandlerState(
    val name: ChangeEventHandlerName,
    val status: HandlerStatus,
    val attempts: Int,
    val lastError: String? = null
)

data class ReceivedNotification(
    val id: Long,
    val changeEvent: ChangeEvent,
    val form: NotificationForm,
    val status: ReceivedNotificationStatus,
    val attempts: Int,
    val receivedAt: ZonedDateTime,
    val lastAttemptAt: ZonedDateTime?,
    val handlers: List<HandlerState>
)

enum class StoreOutcome {
    /**
     * Stored as a new notification, to be handled.
     */
    STORED,

    /**
     * Stored as a new notification to which no handler applies, so there is nothing to handle.
     */
    STORED_WITHOUT_HANDLERS,

    /**
     * Stored as the twin of the same change that ZAC received before in the other form; it is not handled.
     */
    TWIN,

    /**
     * Received before; it is handled already or will be.
     */
    ALREADY_RECEIVED,

    /**
     * Received before and failed for good; it is handled again.
     */
    SCHEDULED_AGAIN
}

enum class ScheduleAgainOutcome {
    SCHEDULED_AGAIN,
    NOT_FOUND,

    /**
     * The notification exists but did not fail for good, so it is handled already or will be.
     */
    NOT_FAILED
}
