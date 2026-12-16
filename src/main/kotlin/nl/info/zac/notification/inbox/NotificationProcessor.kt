/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import jakarta.annotation.PreDestroy
import jakarta.annotation.Priority
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.Initialized
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import jakarta.interceptor.Interceptor
import nl.info.zac.authentication.LoggedInUserProvider.Companion.FUNCTIONEEL_GEBRUIKER
import nl.info.zac.authentication.runAsLoggedInUser
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.handler.ChangeEventHandler
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.notification.log.ExpiredNotificationsRemoved
import nl.info.zac.notification.log.NotificationFailedForGood
import nl.info.zac.notification.log.NotificationHandlingFailed
import nl.info.zac.notification.log.NotificationLeaseLost
import nl.info.zac.notification.log.NotificationProcessed
import nl.info.zac.notification.log.NotificationProcessingFailed
import nl.info.zac.notification.log.ReceivedNotificationUnreadable
import nl.info.zac.signalering.SignaleringMailVerzondenRepository
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Handles the received notifications in the background, one at a time: every [POLL_INTERVAL], and at once when
 * [wakeUp] is called after a notification was stored. A handler that fails is tried again with a growing delay, until
 * the maximum number of attempts. Every [RETENTION_INTERVAL] it removes the notifications whose retention has passed.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
@Suppress("TooManyFunctions")
class NotificationProcessor @Inject constructor(
    private val receivedNotificationRepository: ReceivedNotificationRepository,
    private val changeEventHandlers: ChangeEventHandlers,
    private val signaleringMailVerzondenRepository: SignaleringMailVerzondenRepository,

    @ConfigProperty(name = "NOTIFICATION_PROCESSING_MAX_ATTEMPTS", defaultValue = "10")
    private val maxAttempts: Int,

    @ConfigProperty(name = "NOTIFICATION_FAILED_RETENTION_DAYS", defaultValue = "14")
    private val failedRetentionDays: Int
) {
    companion object {
        private val LOG = ZacLogger.getLogger(NotificationProcessor::class)

        val POLL_INTERVAL: Duration = Duration.ofSeconds(5)
        val RETENTION_INTERVAL: Duration = Duration.ofHours(1)
        val LEASE: Duration = Duration.ofMinutes(5)

        /**
         * After this many notifications a round ends and the next one starts at once, so that the hourly removal of
         * expired notifications, which runs on the same thread, also runs while notifications keep arriving.
         */
        const val MAX_NOTIFICATIONS_PER_ROUND = 100

        /**
         * Later than the default observer priority of the other startup observers, such as the database migrations
         * and [nl.info.zac.configuration.ConfigurationService.onStartup], and later than
         * [nl.info.zac.cache.ZtcCacheRefresher.onStartup], so that the handlers find what they need.
         */
        private const val STARTUP_OBSERVER_PRIORITY = Interceptor.Priority.APPLICATION + 700

        /**
         * Open Notificaties delivers a notification again for up to about a day, so a handled one is kept longer.
         */
        val HANDLED_RETENTION: Duration = Duration.ofDays(2)
        private val FIRST_RETRY_DELAY: Duration = Duration.ofSeconds(30)
        private val MAX_RETRY_DELAY: Duration = Duration.ofHours(1)
        private const val MAX_DOUBLINGS = 7

        /**
         * The delay after the failed [attempt], counted from 1: 30 seconds, doubling, at most an hour.
         */
        fun retryDelay(attempt: Int): Duration =
            FIRST_RETRY_DELAY.multipliedBy(1L shl (attempt - 1).coerceIn(0, MAX_DOUBLINGS)).coerceAtMost(MAX_RETRY_DELAY)
    }

    private enum class HandlerOutcome { SUCCEEDED, FAILED, EXHAUSTED, POSTPONED, STOPPED, LEASE_LOST }

    private lateinit var executor: ScheduledExecutorService

    @Volatile
    private var isStopping = false
    private val isWakeUpPending = AtomicBoolean(false)

    fun onStartup(
        @Observes @Initialized(ApplicationScoped::class) @Priority(STARTUP_OBSERVER_PRIORITY)
        @Suppress("UNUSED_PARAMETER")
        event: Any
    ) {
        executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "notification-processor").apply { isDaemon = true }
        }
        executor.scheduleWithFixedDelay(
            ::processDue,
            POLL_INTERVAL.toMillis(),
            POLL_INTERVAL.toMillis(),
            TimeUnit.MILLISECONDS
        )
        executor.scheduleWithFixedDelay(::removeExpired, 1, RETENTION_INTERVAL.toMinutes(), TimeUnit.MINUTES)
    }

    @PreDestroy
    fun stop() {
        isStopping = true
        if (this::executor.isInitialized) {
            executor.shutdownNow()
        }
    }

    /**
     * Handles the notifications that are due as soon as the worker is free, instead of at its next round.
     */
    fun wakeUp() {
        if (!this::executor.isInitialized || !isWakeUpPending.compareAndSet(false, true)) return
        try {
            executor.execute {
                isWakeUpPending.set(false)
                processDue()
            }
        } catch (_: RejectedExecutionException) {
            isWakeUpPending.set(false)
        }
    }

    /**
     * Claims and handles one notification at a time, so that the lease covers the notification that is handled, until
     * none is due, [MAX_NOTIFICATIONS_PER_ROUND] are handled, or ZAC stops the worker. Checks [isStopping] as well as
     * the interrupt, because a handler may swallow the interrupt. Catches every [Throwable], also an [Error], because
     * it runs on the worker thread, where a throwable that escapes would cancel all later rounds.
     */
    @Suppress("TooGenericExceptionCaught")
    fun processDue() {
        try {
            repeat(MAX_NOTIFICATIONS_PER_ROUND) {
                if (isStopping || Thread.currentThread().isInterrupted) return
                val claim = receivedNotificationRepository.claimNext(LEASE) ?: return
                process(claim)
            }
            wakeUp()
        } catch (throwable: Throwable) {
            LOG.warning(NotificationProcessingFailed, throwable)
        }
    }

    fun process(claim: NotificationClaim) =
        ZacLogger.withUnitOfWork(UnitOfWorkType.NOTIFICATION) {
            runAsLoggedInUser(FUNCTIONEEL_GEBRUIKER) { readOrFail(claim)?.let { runHandlers(it, claim) } }
        }

    /**
     * A notification that cannot be mapped would otherwise be claimed again after every lease, and never be listed or
     * removed. A database error is not caught: the notification is claimed again when its lease has expired.
     */
    private fun readOrFail(claim: NotificationClaim): ReceivedNotification? =
        try {
            receivedNotificationRepository.find(claim.id)
        } catch (unreadableReceivedNotificationException: UnreadableReceivedNotificationException) {
            LOG.severe(ReceivedNotificationUnreadable(claim.id), unreadableReceivedNotificationException)
            receivedNotificationRepository.failUnreadable(claim)
            null
        }

    /**
     * Runs, in their fixed order, the handlers that did not succeed yet. A handler whose prerequisite failed in this
     * attempt waits for the next one, which is not a failure of its own. Catches every [Throwable], so that a handler
     * that throws an [Error] counts its attempts and fails for good, instead of being claimed again after every lease.
     * A handler that fails because ZAC stops and interrupts the worker has not had a real attempt: the attempt is not
     * recorded, and the notification keeps its lease, so that it is handled again once the lease has expired.
     * A handler that already used its last attempt, because ZAC stopped before it ended that attempt, is not run
     * again. The lease is renewed before each handler; when another instance claimed the notification in the
     * meantime, this instance leaves it to that one.
     */
    private fun runHandlers(notification: ReceivedNotification, claim: NotificationClaim) {
        val changeEvent = notification.changeEvent
        val applying = notification.handlers.map { it.name }.toSet()
        val succeeded = notification.handlers.filter { it.status == HandlerStatus.GESLAAGD }.map { it.name }.toMutableSet()
        val failed = mutableListOf<HandlerState>()
        for (handler in changeEventHandlers.named(applying - succeeded)) {
            val handlerState = notification.handlers.single { it.name == handler.name }
            val isPrerequisiteMet = handler.runsAfter.intersect(applying).all { it in succeeded }
            when (runHandler(handler, handlerState, changeEvent, claim, isPrerequisiteMet)) {
                HandlerOutcome.SUCCEEDED -> succeeded += handler.name
                HandlerOutcome.FAILED -> failed += handlerState.copy(
                    status = HandlerStatus.MISLUKT,
                    attempts = handlerState.attempts + 1
                )
                HandlerOutcome.EXHAUSTED -> failed += handlerState
                HandlerOutcome.POSTPONED -> Unit
                HandlerOutcome.STOPPED -> {
                    Thread.currentThread().interrupt()
                    return
                }
                HandlerOutcome.LEASE_LOST -> return leaseLost(claim)
            }
        }
        finishAttempt(notification, claim, isDone = succeeded.containsAll(applying), failed = failed)
    }

    private fun runHandler(
        handler: ChangeEventHandler,
        handlerState: HandlerState,
        changeEvent: ChangeEvent,
        claim: NotificationClaim,
        isPrerequisiteMet: Boolean
    ) = when {
        handlerState.status == HandlerStatus.MISLUKT && handlerState.attempts >= maxAttempts -> HandlerOutcome.EXHAUSTED
        !isPrerequisiteMet -> HandlerOutcome.POSTPONED
        !receivedNotificationRepository.renewLease(claim, LEASE) -> HandlerOutcome.LEASE_LOST
        else -> handleAndRecord(handler, changeEvent, claim)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun handleAndRecord(
        handler: ChangeEventHandler,
        changeEvent: ChangeEvent,
        claim: NotificationClaim
    ): HandlerOutcome {
        val error = try {
            handler.handle(changeEvent)
            null
        } catch (throwable: Throwable) {
            throwable
        }
        if (error != null && isStoppedBy(error)) return HandlerOutcome.STOPPED
        error?.let {
            LOG.warning(
                NotificationHandlingFailed(
                    handler = handler.name.code,
                    channel = changeEvent.channel,
                    resource = changeEvent.resource,
                    resourceUrl = changeEvent.resourceUrl,
                    action = changeEvent.action
                ),
                it
            )
        }
        return when {
            !receivedNotificationRepository.recordHandlerResult(claim, handler.name, error) -> HandlerOutcome.LEASE_LOST
            error == null -> HandlerOutcome.SUCCEEDED
            else -> HandlerOutcome.FAILED
        }
    }

    private fun leaseLost(claim: NotificationClaim) = LOG.warning(NotificationLeaseLost(claim.id))

    /**
     * A handler that waited for a prerequisite had no attempt yet, so each handler counts its own attempts against
     * the maximum, and the delay grows with the attempts of the failed handler that failed most often.
     */
    private fun finishAttempt(
        notification: ReceivedNotification,
        claim: NotificationClaim,
        isDone: Boolean,
        failed: List<HandlerState>
    ) {
        val attempt = notification.attempts + 1
        val mostHandlerAttempts = failed.maxOfOrNull { it.attempts } ?: attempt
        val status = when {
            isDone -> ReceivedNotificationStatus.VERWERKT
            mostHandlerAttempts >= maxAttempts -> ReceivedNotificationStatus.MISLUKT
            else -> ReceivedNotificationStatus.TE_VERWERKEN
        }
        val isFinished = receivedNotificationRepository.finishAttempt(
            claim = claim,
            status = status,
            retryDelay = if (status == ReceivedNotificationStatus.TE_VERWERKEN) {
                retryDelay(mostHandlerAttempts)
            } else {
                Duration.ZERO
            }
        )
        if (!isFinished) return leaseLost(claim)
        val changeEvent = notification.changeEvent
        LOG.info(
            NotificationProcessed(
                receivedNotificationId = notification.id,
                channel = changeEvent.channel,
                resource = changeEvent.resource,
                resourceUrl = changeEvent.resourceUrl,
                action = changeEvent.action,
                attempt = attempt,
                status = status,
                failedHandlers = failed.map { it.name.code }
            )
        )
        if (status == ReceivedNotificationStatus.MISLUKT) {
            LOG.severe(
                NotificationFailedForGood(
                    receivedNotificationId = notification.id,
                    channel = changeEvent.channel,
                    resource = changeEvent.resource,
                    resourceUrl = changeEvent.resourceUrl,
                    action = changeEvent.action,
                    attempts = mostHandlerAttempts,
                    failedHandlers = failed.map { it.name.code }
                )
            )
        }
    }

    /**
     * A failed notification is kept at least as long as a handled one, so that a late delivery of it is still
     * recognised. Catches every [Throwable] for the same reason as [processDue].
     */
    @Suppress("TooGenericExceptionCaught")
    fun removeExpired() {
        try {
            ZacLogger.withUnitOfWork(UnitOfWorkType.NOTIFICATION) {
                val notificationCount = receivedNotificationRepository.removeExpired(
                    handledRetention = HANDLED_RETENTION,
                    failedRetention = Duration.ofDays(failedRetentionDays.toLong()).coerceAtLeast(HANDLED_RETENTION)
                )
                val signaleringMailRecordCount = signaleringMailVerzondenRepository.removeOlderThan(HANDLED_RETENTION)
                LOG.fine(ExpiredNotificationsRemoved(notificationCount, signaleringMailRecordCount))
            }
        } catch (throwable: Throwable) {
            LOG.warning(NotificationProcessingFailed, throwable)
        }
    }

    /**
     * An interrupt from outside the worker, for example from a pool that a client library uses, is a failure like any
     * other; only an interrupt while ZAC stops the worker is not an attempt.
     */
    private fun isStoppedBy(throwable: Throwable) =
        isStopping && (
            Thread.currentThread().isInterrupted ||
                generateSequence(throwable) { it.cause }.any { it is InterruptedException }
            )
}
