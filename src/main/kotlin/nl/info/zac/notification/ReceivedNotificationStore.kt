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
     * Remembers [notification] and tells whether it was received for the first time.
     */
    fun register(notification: Notification): Boolean

    /**
     * Forgets [notification], so that it is handled again when Open Notificaties delivers it again.
     */
    fun forget(notification: Notification)
}
