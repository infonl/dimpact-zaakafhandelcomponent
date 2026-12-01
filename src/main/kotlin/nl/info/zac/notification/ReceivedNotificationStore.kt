/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

/**
 * Keeps the notifications received in the last minute, so that a notification that Open Notificaties delivers again,
 * after a timeout or an error, is handled only once.
 */
interface ReceivedNotificationStore {
    /**
     * Remembers [notification] as being handled, unless it was received before, and tells which receipt this is.
     */
    fun register(notification: Notification): NotificationReceipt

    /**
     * Remembers that [notification] was handled, so that a later delivery of it is acknowledged without handling it.
     */
    fun markHandled(notification: Notification)

    /**
     * Forgets [notification], so that it is handled again when Open Notificaties delivers it again.
     */
    fun forget(notification: Notification)
}

enum class NotificationReceipt {
    FIRST,

    /**
     * The notification was received before and is still being handled; its outcome is not known yet.
     */
    IN_PROGRESS,

    HANDLED
}
