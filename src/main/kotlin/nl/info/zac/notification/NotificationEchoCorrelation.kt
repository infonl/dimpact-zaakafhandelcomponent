/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger

/**
 * Remembers which user made each write that ZAC sends to a ZGW API, so that the notification about that write gets
 * that user as actor instead of the functionele gebruiker. A notification matches one write exactly, by resource and
 * action, and uses it up; [WINDOW] only removes writes whose notification never came.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class NotificationEchoCorrelation {
    companion object {
        private val LOG = Logger.getLogger(NotificationEchoCorrelation::class.java.name)
        val WINDOW: Duration = Duration.ofSeconds(15)
        private const val MAX_RECORDED_WRITES = 10_000

        /**
         * The last two path segments, such as `rollen/<uuid>`. ZAC and Open Zaak may name the same resource with a
         * different host or base path, so the key ignores both.
         */
        fun resourceKey(resourceUrl: URI) = resourceUrl.path.trimEnd('/').split('/').takeLast(2).joinToString("/")
    }

    private val writes = ConcurrentHashMap<Pair<String, Action>, RecordedWrite>()

    internal var clock: Clock = Clock.systemUTC()

    fun recordWrite(resourceUrl: URI, action: Action, actorUsername: String) {
        val now = clock.instant()
        if (writes.size >= MAX_RECORDED_WRITES) {
            writes.entries.removeIf { isExpired(it.value, now) }
        }
        writes[resourceKey(resourceUrl) to action] = RecordedWrite(actorUsername, now)
    }

    /**
     * The user who made the write this notification is about, or `null` when ZAC did not make it within [WINDOW].
     */
    fun matchNotification(resourceUrl: URI, action: Action): String? {
        val now = clock.instant()
        val write = writes.remove(resourceKey(resourceUrl) to action)?.takeUnless { isExpired(it, now) }
        write?.let {
            LOG.fine {
                "Notification for $action ${resourceKey(resourceUrl)} matched a write after " +
                    "${Duration.between(it.at, now).toMillis()} ms"
            }
        }
        return write?.actorUsername
    }

    private fun isExpired(write: RecordedWrite, now: Instant) = Duration.between(write.at, now) > WINDOW
}
