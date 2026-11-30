/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.log.Employee
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.log.NotificationEchoExpired
import nl.info.zac.notification.log.NotificationEchoMatched
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Remembers which user made each write that ZAC sends to a ZGW API, so that the notification about that write gets
 * that user as actor instead of the functionele gebruiker. A notification matches one write exactly, by resource and
 * action, and uses it up; writes to the same resource match in the order they were made. [WINDOW] only removes
 * writes whose notification never came.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class NotificationEchoCorrelation {
    companion object {
        private val LOG = ZacLogger.getLogger(NotificationEchoCorrelation::class)
        val WINDOW: Duration = Duration.ofSeconds(15)
        private const val MAX_RECORDED_RESOURCES = 10_000

        /**
         * The last two path segments, such as `rollen/<uuid>`. ZAC and Open Zaak may name the same resource with a
         * different host or base path, so the key ignores both.
         */
        fun resourceKey(resourceUrl: URI) = resourceUrl.path.trimEnd('/').split('/').takeLast(2).joinToString("/")
    }

    private val writes = ConcurrentHashMap<Pair<String, Action>, ArrayDeque<RecordedWrite>>()

    internal var clock: Clock = Clock.systemUTC()

    fun recordWrite(resourceUrl: URI, action: Action, actorUsername: String) {
        val now = clock.instant()
        if (writes.size >= MAX_RECORDED_RESOURCES) {
            writes.keys.forEach { key -> writes.computeIfPresent(key) { _, queue -> queue.withoutExpired(now) } }
        }
        writes.compute(resourceKey(resourceUrl) to action) { _, queue ->
            (queue ?: ArrayDeque()).apply { addLast(RecordedWrite(actorUsername, now)) }
        }
    }

    /**
     * The user who made the write this notification is about, or `null` when ZAC did not make it within [WINDOW].
     */
    fun matchNotification(resourceUrl: URI, action: Action): String? {
        val now = clock.instant()
        var write: RecordedWrite? = null
        writes.computeIfPresent(resourceKey(resourceUrl) to action) { _, queue ->
            queue.withoutExpired(now)?.apply { write = removeFirst() }?.takeIf { it.isNotEmpty() }
        }
        write?.let {
            LOG.fine(
                NotificationEchoMatched(
                    action = action,
                    resource = resourceKey(resourceUrl),
                    durationMs = Duration.between(it.at, now).toMillis()
                )
            )
        }
        return write?.actorUsername
    }

    private fun ArrayDeque<RecordedWrite>.withoutExpired(now: Instant): ArrayDeque<RecordedWrite>? {
        while (firstOrNull()?.let { isExpired(it, now) } == true) {
            val expired = removeFirst()
            LOG.fine(NotificationEchoExpired(actor = Employee(expired.actorUsername)))
        }
        return takeIf { it.isNotEmpty() }
    }

    private fun isExpired(write: RecordedWrite, now: Instant) = Duration.between(write.at, now) > WINDOW
}
