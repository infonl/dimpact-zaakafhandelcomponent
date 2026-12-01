/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Keeps the received notifications in the memory of this ZAC instance, for [RETENTION] and up to
 * [MAX_RECEIVED_NOTIFICATIONS].
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class InMemoryReceivedNotificationStore : ReceivedNotificationStore {
    companion object {
        val RETENTION: Duration = Duration.ofMinutes(1)
        const val MAX_RECEIVED_NOTIFICATIONS = 10_000
    }

    private class Receipt(val receivedAt: Instant, var isHandled: Boolean = false)

    private val receipts = LinkedHashMap<NotificationIdentity, Receipt>()

    internal var clock: Clock = Clock.systemUTC()

    @Synchronized
    override fun register(notification: Notification): NotificationReceipt {
        val now = clock.instant()
        receipts.entries.iterator().let { entries ->
            while (entries.hasNext()) {
                val entry = entries.next()
                if (Duration.between(entry.value.receivedAt, now) <= RETENTION &&
                    receipts.size < MAX_RECEIVED_NOTIFICATIONS
                ) {
                    break
                }
                entries.remove()
            }
        }
        return when (receipts.putIfAbsent(notification.identity(), Receipt(now))?.isHandled) {
            null -> NotificationReceipt.FIRST
            true -> NotificationReceipt.HANDLED
            false -> NotificationReceipt.IN_PROGRESS
        }
    }

    @Synchronized
    override fun markHandled(notification: Notification) {
        receipts[notification.identity()]?.isHandled = true
    }

    @Synchronized
    override fun forget(notification: Notification) {
        receipts.remove(notification.identity())
    }

    private fun Notification.identity() =
        NotificationIdentity(
            channel = channel,
            resourceUrl = resourceUrl,
            action = action,
            creationDateTime = creationDateTime.toInstant()
        )
}
