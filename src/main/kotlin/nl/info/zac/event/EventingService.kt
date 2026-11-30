/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.event

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.ContextNotActiveException
import jakarta.enterprise.event.Event
import jakarta.enterprise.event.NotificationOptions
import jakarta.enterprise.event.Observes
import jakarta.enterprise.event.TransactionPhase
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.event.log.SignaleringEventHandlingFailed
import nl.info.zac.log.ZacLogger
import nl.info.zac.signalering.event.SignaleringEvent
import nl.info.zac.signalering.event.signaleringEvent
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.util.event.JobEvent
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import nl.info.zac.websocket.log.ScreenEventDeliveryRejected
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

@ApplicationScoped
@AllOpen
@NoArgConstructor
class EventingService @Inject constructor(
    private val screenUpdateEvent: Event<ScreenEvent>,
    private val signaleringEvent: Event<SignaleringEvent<*>>,
    private val signaleringJobEvent: Event<JobEvent>,
    private val loggedInUserInstance: Instance<LoggedInUser>,
    private val requestOriginInstance: Instance<RequestOrigin>,
    private val committedScreenEvent: Event<CommittedScreenEvent>,
    @ScreenEventDeliveryExecutor
    private val screenEventDeliveryExecutor: Executor,
    private val screenEventDeliveryStatistics: ScreenEventDeliveryStatistics
) {
    companion object {
        private val LOG = ZacLogger.getLogger(EventingService::class)
    }

    /**
     * Send [ScreenEvent]s to Observer(s), which pass them on to the websocket connections whose user may read them.
     *
     * The event is stamped with the user that caused it, and with the browser tab when a REST request of that
     * user created it, before it is fired, while the user session is still in scope: the observer runs on another
     * thread, where it no longer is. Background work and system work run as a user that is not the session's, so
     * their events carry no tab.
     *
     * An actor that is already set, such as the user whose write a notification echoes, is kept.
     *
     * The observers run on [screenEventDeliveryExecutor], apart from the other asynchronous events.
     *
     * Prefer using the factory methods on [ScreenEventType] to create these events.
     */
    fun send(event: ScreenEvent) {
        stamp(event)
        fire(event)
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
        fire(committed.screenEvent)
    }

    /**
     * The delivery executor has a bounded queue. When it is full the event is not sent: its clients read the data
     * again when they reconnect.
     */
    private fun fire(event: ScreenEvent) {
        screenEventDeliveryStatistics.recordDeliveryQueued()
        try {
            screenUpdateEvent.fireAsync(event, NotificationOptions.ofExecutor(screenEventDeliveryExecutor))
                .whenComplete { _, _ -> screenEventDeliveryStatistics.recordDeliveryFinished() }
        } catch (_: RejectedExecutionException) {
            screenEventDeliveryStatistics.recordDeliveryFinished()
            screenEventDeliveryStatistics.recordRejected()
            LOG.warning(
                ScreenEventDeliveryRejected(
                    opcode = event.opcode,
                    screenEventType = event.objectType,
                    pendingDeliveries = screenEventDeliveryStatistics.pendingDeliveries()
                )
            )
        }
    }

    private fun stamp(event: ScreenEvent) {
        event.actorUsername = event.actorUsername ?: loggedInUserInstance.get().username
        event.originTabId = event.originTabId ?: originTabIdOfRequest()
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
            LOG.severe(
                SignaleringEventHandlingFailed(
                    opcode = event.opcode.toString(),
                    signaleringType = event.objectType.toString(),
                    objectId = event.objectId.toString()
                ),
                throwable
            )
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
