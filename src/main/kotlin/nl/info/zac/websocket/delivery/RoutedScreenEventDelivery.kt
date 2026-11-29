/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.delivery

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.ScreenEventConnection
import nl.info.zac.websocket.ScreenEventConnectionRegistry
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.audience.ScreenEventAudienceResolver
import nl.info.zac.websocket.audience.ScreenEventAudienceService
import nl.info.zac.websocket.event.ScreenEvent
import java.time.Duration
import java.time.Instant

/**
 * Sends a screen event to every connection whose user may read it, except to the browser tab whose request
 * created it. A connection of the user who caused the event gets it marked as `byYou`. The tab id comes from the
 * client, so a tab is only left out when it belongs to the user who caused the event.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class RoutedScreenEventDelivery @Inject constructor(
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry,
    private val screenEventAudienceResolver: ScreenEventAudienceResolver,
    private val screenEventAudienceService: ScreenEventAudienceService,
    private val screenEventDeliveryStatistics: ScreenEventDeliveryStatistics
) {
    companion object {
        private val JSON_MAPPER = ObjectMapper()
        const val BY_YOU_FIELD = "byYou"
    }

    fun deliver(event: ScreenEvent) {
        val start = Instant.now()
        val connectedUsers = screenEventConnectionRegistry.listConnections()
            .mapNotNull { connection -> connection.loggedInUser()?.let { connection to it } }
            .filterNot { (connection, user) -> isOriginTab(connection, user, event) }
        if (connectedUsers.isEmpty()) return
        val recipients = screenEventAudienceService.recipients(
            audience = screenEventAudienceResolver.audienceOf(event),
            users = connectedUsers.map { it.second }.distinctBy { it.username }
        )
        val messages = mutableMapOf<Boolean, String>()
        val deliveries = connectedUsers.filter { (_, user) -> user.username in recipients }
        deliveries.forEach { (connection, user) ->
            val isByYou = user.username == event.actorUsername
            connection.send(messages.getOrPut(isByYou) { message(event, isByYou) })
        }
        screenEventDeliveryStatistics.recordDelivery(event.objectType, deliveries.size, Duration.between(start, Instant.now()))
    }

    private fun isOriginTab(connection: ScreenEventConnection, user: LoggedInUser, event: ScreenEvent) =
        connection.tabId == event.originTabId && user.username == event.actorUsername

    private fun message(event: ScreenEvent, isByYou: Boolean) =
        JSON_MAPPER.valueToTree<ObjectNode>(event).put(BY_YOU_FIELD, isByYou).toString()
}
