/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.ContextNotActiveException
import jakarta.inject.Inject
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.event.EventingService
import nl.info.zac.event.RequestOrigin
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.log.NotificationEchoMatched
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.event.ScreenEvent
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Remembers which user, and which browser tab, made each write that ZAC sends to a ZGW API, so that the notification
 * about that write gets that user as actor instead of the functionele gebruiker. A notification matches one write
 * by resource and action, made within [MATCH_TOLERANCE] of the `aanmaakdatum` of the notification, and uses it up.
 * The time of the write is taken from the clock of the ZGW API when it is known, so that a difference between the
 * clocks of ZAC and the ZGW API does not prevent the match.
 * How late Open Notificaties delivers the notification does not matter, as long as [recordedWriteStore] still keeps
 * the write.
 *
 * It also lets ZAC send the screen events of its own writes itself, see [sendScreenEventsDirectly].
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class NotificationEchoCorrelation @Inject constructor(
    private val eventingService: EventingService,
    private val requestOrigin: RequestOrigin,
    private val recordedWriteStore: RecordedWriteStore
) {
    companion object {
        private val LOG = ZacLogger.getLogger(NotificationEchoCorrelation::class)
        val MATCH_TOLERANCE: Duration = Duration.ofSeconds(5)

        private val directScreenEvents = ThreadLocal<DirectScreenEvents?>()

        /**
         * The last two path segments, such as `rollen/<uuid>`. ZAC and Open Zaak may name the same resource with a
         * different host or base path, so the key ignores both.
         */
        fun resourceKey(resourceUrl: URI) = resourceUrl.path.trimEnd('/').split('/').takeLast(2).joinToString("/")
    }

    internal var clock: Clock = Clock.systemUTC()

    /**
     * @param writtenAt when the ZGW API answered, by its own clock, or `null` when it is not known
     */
    fun recordWrite(resourceUrl: URI, action: Action, actorUsername: String, writtenAt: Instant? = null) {
        val now = clock.instant()
        val currentDirectScreenEvents = directScreenEvents.get()
        recordedWriteStore.add(
            RecordedWrite(
                resourceKey = resourceKey(resourceUrl) to action,
                actorUsername = actorUsername,
                originTabId = originTabIdOfRequest(),
                at = now,
                directScreenEvents = currentDirectScreenEvents,
                writtenAt = writtenAt ?: now
            ),
            now
        )
        currentDirectScreenEvents?.countWrite()
    }

    /**
     * The write this notification is about, or `null` when ZAC did not make it or no longer keeps it.
     */
    fun matchNotification(resourceUrl: URI, action: Action, creationDateTime: Instant): RecordedWrite? {
        val now = clock.instant()
        val write = candidateWrites(
            resourceUrl = resourceUrl,
            action = action,
            creationDateTime = creationDateTime,
            now = now
        )
            .firstOrNull { recordedWriteStore.remove(it) }
            ?: return null
        LOG.fine(
            NotificationEchoMatched(
                action = action,
                resource = write.resourceKey.first,
                durationMs = Duration.between(write.at, now).toMillis()
            )
        )
        return write
    }

    /**
     * The write this notification is about, as [matchNotification] finds it, but without using it up, so that
     * [matchNotification] still finds it for the same notification.
     */
    fun findWrite(resourceUrl: URI, action: Action, creationDateTime: Instant): RecordedWrite? =
        candidateWrites(
            resourceUrl = resourceUrl,
            action = action,
            creationDateTime = creationDateTime,
            now = clock.instant()
        ).firstOrNull()

    private fun candidateWrites(resourceUrl: URI, action: Action, creationDateTime: Instant, now: Instant) =
        recordedWriteStore.find(resourceKey(resourceUrl) to action, now)
            .map { it to Duration.between(it.writtenAt, creationDateTime).abs() }
            .filter { (_, distance) -> distance <= MATCH_TOLERANCE }
            .sortedBy { (_, distance) -> distance }
            .map { (write, _) -> write }

    /**
     * Makes [writes] and sends [screenEvents] once they recorded a write, also when they fail halfway, so that the
     * screens do not wait for the notifications about those writes. Those notifications then do not send these
     * screen events again. Writes that are not recorded, such as those of system work, keep getting their screen
     * events from their notifications.
     */
    fun <T> sendScreenEventsDirectly(screenEvents: Set<ScreenEvent>, writes: () -> T): T =
        sendScreenEventsDirectly(screenEvents, { screenEvents }, writes)

    /**
     * As [sendScreenEventsDirectly], but when the writes succeed it sends the screen events that [completed] makes
     * from their result, for example with the detail id of the object that the writes created. A screen event of
     * the notification matches one of [screenEvents] by type and resource, without its detail.
     */
    fun <T> sendScreenEventsDirectly(
        screenEvents: Set<ScreenEvent>,
        completed: (T) -> Set<ScreenEvent>,
        writes: () -> T
    ): T {
        val enclosingDirectScreenEvents = directScreenEvents.get()
        val currentDirectScreenEvents = DirectScreenEvents(screenEvents, enclosingDirectScreenEvents)
        directScreenEvents.set(currentDirectScreenEvents)
        var screenEventsToSend = screenEvents
        try {
            return writes().also { screenEventsToSend = completed(it) }
        } finally {
            directScreenEvents.set(enclosingDirectScreenEvents)
            if (currentDirectScreenEvents.hasWrites) {
                screenEventsToSend.forEach(eventingService::sendAfterCommit)
            }
        }
    }

    /**
     * Background work runs as a user that is not the session's, so its writes carry no tab.
     */
    private fun originTabIdOfRequest() =
        if (LoggedInUserProvider.asyncContextUser.get() == null) {
            try {
                requestOrigin.tabId
            } catch (_: ContextNotActiveException) {
                null
            }
        } else {
            null
        }
}
