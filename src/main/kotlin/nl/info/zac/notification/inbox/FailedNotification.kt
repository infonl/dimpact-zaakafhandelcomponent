/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import java.time.ZonedDateTime

/**
 * A notification that failed for good, as the list for beheer holds it.
 */
sealed interface FailedNotification {
    class Readable(val notification: ReceivedNotification) : FailedNotification

    /**
     * A notification whose row holds a value that this version of ZAC cannot map, with its values as stored, so that
     * beheer can still see it.
     */
    @Suppress("LongParameterList")
    class Unreadable(
        val id: Long,
        val form: String,
        val channel: String,
        val resource: String,
        val action: String,
        val mainResourceUrl: String,
        val resourceUrl: String,
        val creationDateTime: ZonedDateTime,
        val receivedAt: ZonedDateTime,
        val lastAttemptAt: ZonedDateTime?,
        val attempts: Int,
        val failedHandlers: List<StoredFailedHandler>
    ) : FailedNotification

    /**
     * A failed handler with its code as stored, which may be a code that this version of ZAC no longer knows.
     */
    data class StoredFailedHandler(val code: String, val attempts: Int, val lastError: String?)
}
