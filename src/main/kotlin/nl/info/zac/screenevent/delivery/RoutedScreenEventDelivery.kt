/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.delivery

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.log.ZacLogger
import nl.info.zac.screenevent.ScreenEventConnection
import nl.info.zac.screenevent.ScreenEventConnectionRegistry
import nl.info.zac.screenevent.ScreenEventDeliveryStatistics
import nl.info.zac.screenevent.audience.ScreenEventAudienceResolver
import nl.info.zac.screenevent.audience.ScreenEventAudienceService
import nl.info.zac.screenevent.audience.ScreenEventAudienceUnavailableException
import nl.info.zac.screenevent.audience.screenEventReaderKey
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.log.ScreenEventDeliveryGaveUp
import nl.info.zac.screenevent.log.ScreenEventDeliveryRetryScheduled
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Sends a screen event to every connection whose user may read it, except to the browser tab whose request
 * created it. A connection of the user who caused the event gets it marked as `byYou`. The tab id comes from the
 * client, so a tab is only left out when it belongs to the user who caused the event.
 *
 * When the audience cannot be determined for now, the delivery is tried again after each of [RETRY_DELAYS]. When it
 * still cannot, the clients that were connected when the event arrived are made to read everything again, because
 * they may have missed it.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
@Suppress("LongParameterList")
class RoutedScreenEventDelivery @Inject constructor(
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry,
    private val screenEventAudienceResolver: ScreenEventAudienceResolver,
    private val screenEventAudienceService: ScreenEventAudienceService,
    private val screenEventDeliveryStatistics: ScreenEventDeliveryStatistics,
    private val screenEventCoalescer: ScreenEventCoalescer,
    private val screenEventDeliveryScheduler: ScreenEventDeliveryScheduler,
    private val screenEventResync: ScreenEventResync
) {
    companion object {
        private val LOG = ZacLogger.getLogger(RoutedScreenEventDelivery::class)
        private val JSON_MAPPER = ObjectMapper()
        val RETRY_DELAYS: List<Duration> = listOf(Duration.ofSeconds(2), Duration.ofSeconds(8), Duration.ofSeconds(20))
    }

    internal var clock: Clock = Clock.systemUTC()

    fun deliver(event: ScreenEvent) {
        screenEventCoalescer.coalesce(event) { deliverWithRetries(it, attempt = 1, arrivedAt = clock.instant()) }
    }

    private fun deliverWithRetries(event: ScreenEvent, attempt: Int, arrivedAt: Instant) {
        try {
            route(event)
        } catch (unavailableException: ScreenEventAudienceUnavailableException) {
            val delay = RETRY_DELAYS.getOrNull(attempt - 1)
            if (delay == null) {
                resync(event = event, attempts = attempt, arrivedAt = arrivedAt, exception = unavailableException)
            } else {
                screenEventDeliveryStatistics.recordRetry()
                LOG.warning(
                    ScreenEventDeliveryRetryScheduled(
                        opcode = event.opcode,
                        screenEventType = event.objectType,
                        attempt = attempt,
                        delayMs = delay.toMillis(),
                        errorType = (unavailableException.cause ?: unavailableException).javaClass.name
                    )
                )
                screenEventDeliveryScheduler.runLater(
                    event = event,
                    delay = delay,
                    step = { deliverWithRetries(event, attempt + 1, arrivedAt) }
                )
            }
        }
    }

    private fun resync(event: ScreenEvent, attempts: Int, arrivedAt: Instant, exception: Exception) {
        screenEventDeliveryStatistics.recordResync()
        val closedConnections = screenEventResync.resyncConnectedBefore(arrivedAt)
        LOG.warning(
            ScreenEventDeliveryGaveUp(
                opcode = event.opcode,
                screenEventType = event.objectType,
                attempts = attempts,
                closedConnections = closedConnections
            ),
            exception
        )
    }

    private fun route(event: ScreenEvent) {
        val start = Instant.now()
        val connectedUsers = screenEventConnectionRegistry.listConnections()
            .mapNotNull { connection -> connection.loggedInUser()?.let { connection to it } }
            .filterNot { (connection, user) -> isOriginTab(connection, user, event) }
        if (connectedUsers.isEmpty()) return
        val resolvedAudience = screenEventAudienceResolver.resolve(event)
        val recipientKeys = screenEventAudienceService.recipients(
            audience = resolvedAudience.audience,
            users = connectedUsers.map { it.second }
        ).map { it.screenEventReaderKey() }.toSet()
        val messages = mutableMapOf<Boolean, String>()
        val deliveries = connectedUsers.filter { (_, user) -> user.screenEventReaderKey() in recipientKeys }
        deliveries.forEach { (connection, user) ->
            val isByYou = user.username == event.actorUsername
            connection.send(messages.getOrPut(isByYou) { message(event, isByYou) })
        }
        resolvedAudience.routed()
        screenEventDeliveryStatistics.recordDelivery(event.objectType, deliveries.size, Duration.between(start, Instant.now()))
    }

    private fun isOriginTab(connection: ScreenEventConnection, user: LoggedInUser, event: ScreenEvent) =
        connection.tabId == event.originTabId && user.username == event.actorUsername

    private fun message(event: ScreenEvent, isByYou: Boolean): String =
        JSON_MAPPER.writeValueAsString(event.forRecipient(isByYou))
}
