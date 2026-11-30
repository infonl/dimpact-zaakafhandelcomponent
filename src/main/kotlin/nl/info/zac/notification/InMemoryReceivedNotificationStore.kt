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

    private val receivedAt = LinkedHashMap<NotificationIdentity, Instant>()

    internal var clock: Clock = Clock.systemUTC()

    @Synchronized
    override fun register(notification: Notification): Boolean {
        val now = clock.instant()
        receivedAt.entries.iterator().let { entries ->
            while (entries.hasNext()) {
                val entry = entries.next()
                if (Duration.between(entry.value, now) <= RETENTION && receivedAt.size < MAX_RECEIVED_NOTIFICATIONS) break
                entries.remove()
            }
        }
        return receivedAt.putIfAbsent(notification.identity(), now) == null
    }

    @Synchronized
    override fun forget(notification: Notification) {
        receivedAt.remove(notification.identity())
    }

    private fun Notification.identity() =
        NotificationIdentity(
            channel = channel,
            resourceUrl = resourceUrl,
            action = action,
            creationDateTime = creationDateTime.toInstant()
        )
}
