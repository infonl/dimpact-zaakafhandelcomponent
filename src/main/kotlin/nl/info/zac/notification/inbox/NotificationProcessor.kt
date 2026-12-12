/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.Initialized
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import nl.info.zac.authentication.LoggedInUserProvider.Companion.FUNCTIONEEL_GEBRUIKER
import nl.info.zac.authentication.runAsLoggedInUser
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.notification.log.ExpiredNotificationsRemoved
import nl.info.zac.notification.log.NotificationFailedForGood
import nl.info.zac.notification.log.NotificationHandlingFailed
import nl.info.zac.notification.log.NotificationProcessed
import nl.info.zac.notification.log.NotificationProcessingFailed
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
        const val BATCH_SIZE = 10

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

    private lateinit var executor: ScheduledExecutorService
    private val isWakeUpPending = AtomicBoolean(false)

    fun onStartup(@Observes @Initialized(ApplicationScoped::class) @Suppress("UNUSED_PARAMETER") event: Any) {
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
     * Runs on the worker thread, where an exception that escapes would cancel all later rounds.
     */
    @Suppress("TooGenericExceptionCaught")
    fun processDue() {
        try {
            do {
                val ids = receivedNotificationRepository.claimDue(BATCH_SIZE, LEASE)
                ids.forEach(::process)
            } while (ids.size == BATCH_SIZE)
        } catch (exception: Exception) {
            LOG.warning(NotificationProcessingFailed, exception)
        }
    }

    fun process(id: Long) =
        ZacLogger.withUnitOfWork(UnitOfWorkType.NOTIFICATION) {
            runAsLoggedInUser(FUNCTIONEEL_GEBRUIKER) { receivedNotificationRepository.find(id)?.let(::runHandlers) }
        }

    /**
     * Runs, in their fixed order, the handlers that did not succeed yet. A handler whose prerequisite failed in this
     * attempt waits for the next one, which is not a failure of its own.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun runHandlers(notification: ReceivedNotification) {
        val changeEvent = notification.changeEvent
        val applying = notification.handlers.map { it.name }.toSet()
        val succeeded = notification.handlers.filter { it.status == HandlerStatus.GESLAAGD }.map { it.name }.toMutableSet()
        val failed = mutableListOf<ChangeEventHandlerName>()
        changeEventHandlers.named(applying - succeeded)
            .forEach { handler ->
                if (!handler.runsAfter.intersect(applying).all { it in succeeded }) return@forEach
                try {
                    handler.handle(changeEvent)
                    receivedNotificationRepository.recordHandlerResult(notification.id, handler.name, null)
                    succeeded += handler.name
                } catch (exception: Exception) {
                    LOG.warning(
                        NotificationHandlingFailed(
                            handler = handler.name.code,
                            channel = changeEvent.channel,
                            resource = changeEvent.resource,
                            resourceUrl = changeEvent.resourceUrl,
                            action = changeEvent.action
                        ),
                        exception
                    )
                    receivedNotificationRepository.recordHandlerResult(notification.id, handler.name, exception)
                    failed += handler.name
                }
            }
        finishAttempt(notification, isDone = succeeded.containsAll(applying), failed = failed)
    }

    private fun finishAttempt(notification: ReceivedNotification, isDone: Boolean, failed: List<ChangeEventHandlerName>) {
        val attempt = notification.attempts + 1
        val status = when {
            isDone -> ReceivedNotificationStatus.VERWERKT
            attempt >= maxAttempts -> ReceivedNotificationStatus.MISLUKT
            else -> ReceivedNotificationStatus.TE_VERWERKEN
        }
        receivedNotificationRepository.finishAttempt(
            id = notification.id,
            status = status,
            retryDelay = if (status == ReceivedNotificationStatus.TE_VERWERKEN) retryDelay(attempt) else Duration.ZERO
        )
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
                failedHandlers = failed.map { it.code }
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
                    attempts = attempt,
                    failedHandlers = failed.map { it.code }
                )
            )
        }
    }

    /**
     * A failed notification is kept at least as long as a handled one, so that a late delivery of it is still
     * recognised.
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
        } catch (exception: Exception) {
            LOG.warning(NotificationProcessingFailed, exception)
        }
    }
}
