/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.event

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.ContextNotActiveException
import jakarta.enterprise.event.Event
import jakarta.enterprise.event.Observes
import jakarta.enterprise.event.TransactionPhase
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.signalering.event.SignaleringEvent
import nl.info.zac.signalering.event.signaleringEvent
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.util.event.JobEvent
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import java.util.logging.Level
import java.util.logging.Logger

@ApplicationScoped
@AllOpen
@NoArgConstructor
class EventingService @Inject constructor(
    private val screenUpdateEvent: Event<ScreenEvent>,
    private val signaleringEvent: Event<SignaleringEvent<*>>,
    private val signaleringJobEvent: Event<JobEvent>,
    private val loggedInUserInstance: Instance<LoggedInUser>,
    private val requestOriginInstance: Instance<RequestOrigin>,
    private val committedScreenEvent: Event<CommittedScreenEvent>
) {
    companion object {
        private val LOG = Logger.getLogger(EventingService::class.java.name)
    }

    /**
     * Send [ScreenEvent]s to Observer(s), which pass them on to the subscribed websocket clients.
     *
     * The event is stamped with the user that caused it, and with the browser tab when a REST request of that
     * user created it, before it is fired, while the user session is still in scope: the observer runs on another
     * thread, where it no longer is. Background work and system work run as a user that is not the session's, so
     * their events carry no tab.
     *
     * An actor that is already set, such as the user whose write a notification echoes, is kept.
     *
     * Prefer using the factory methods on [ScreenEventType] to create these events.
     */
    fun send(event: ScreenEvent) {
        stamp(event)
        screenUpdateEvent.fireAsync(event)
    }

    /**
     * Like [send], but sends the event only after the current transaction has committed, and not at all when it
     * rolls back, so that a client that reads the data again on the event reads the new data. Without a
     * transaction it is sent at once.
     */
    fun sendAfterCommit(event: ScreenEvent) {
        stamp(event)
        committedScreenEvent.fire(CommittedScreenEvent(event))
    }

    fun onCommitted(@Observes(during = TransactionPhase.AFTER_SUCCESS) committed: CommittedScreenEvent) {
        screenUpdateEvent.fireAsync(committed.screenEvent)
    }

    private fun stamp(event: ScreenEvent) {
        event.actorUsername = event.actorUsername ?: loggedInUserInstance.get().username
        event.originTabId = originTabIdOfRequest()
    }

    /**
     * Send [SignaleringEvent]s to Observer(s), which use them to create and/or send signaleringen.
     *
     * Prefer using the [signaleringEvent] factory functions to create these events.
     *
     * CDI does not log a failure of an asynchronous observer, it only completes the returned stage with it.
     */
    fun send(event: SignaleringEvent<*>) {
        signaleringEvent.fireAsync(event).exceptionally { throwable ->
            LOG.log(Level.SEVERE, "Failed to handle signalering event: ${event.opcode} ${event.objectType} ${event.objectId}", throwable)
            null
        }
    }

    /**
     * Send [JobEvent]s to Observer(s), which use them to start a background job of the correct type.
     */
    fun send(event: JobEvent) {
        signaleringJobEvent.fireAsync(event)
    }

    private fun originTabIdOfRequest() =
        if (LoggedInUserProvider.asyncContextUser.get() == null && LoggedInUserProvider.systemUser.get() != true) {
            try {
                requestOriginInstance.get().tabId
            } catch (_: ContextNotActiveException) {
                null
            }
        } else {
            null
        }
}
