/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.ProcessingException
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.brc.exception.BrcRuntimeException
import nl.info.client.zgw.shared.exception.ZgwErrorException
import nl.info.client.zgw.util.extractUuid
import nl.info.zac.event.EventingService
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.NotificationEchoCorrelation
import nl.info.zac.notification.log.BesluitOfNotificationNotRead
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.event.ScreenEventType
import java.net.URI

/**
 * Tells the screens that show the changed resource to read it again. A change that ZAC made itself already sent its
 * screen events directly (ADR 0008), so its echo sends only the events that ZAC did not send.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class ScreenEventChangeEventHandler @Inject constructor(
    private val eventingService: EventingService,
    private val notificationEchoCorrelation: NotificationEchoCorrelation,
    private val brcClientService: BrcClientService
) : ChangeEventHandler {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventChangeEventHandler::class)
    }

    override val name = ChangeEventHandlerName.SCREEN_EVENTS

    override fun appliesTo(changeEvent: ChangeEvent) = true

    override fun handle(changeEvent: ChangeEvent) {
        val write = notificationEchoCorrelation.matchNotification(
            resourceUrl = changeEvent.resourceUrl,
            action = changeEvent.action,
            creationDateTime = changeEvent.creationDateTime.toInstant()
        )
        ScreenEventType.getEvents(
            channel = changeEvent.channel,
            mainResource = changeEvent.mainResourceInfo(),
            resource = changeEvent.resourceInfo(),
            zaakOfBesluit = ::zaakOfBesluit
        ).filterNot { write?.isSentDirectly(it) == true }.forEach {
            it.actorUsername = write?.actorUsername
            it.originTabId = write?.originTabId
            eventingService.send(it)
        }
    }

    private fun zaakOfBesluit(besluit: URI): URI? =
        try {
            brcClientService.readBesluit(besluit.extractUuid()).zaak
        } catch (notFoundException: NotFoundException) {
            LOG.fine(BesluitOfNotificationNotRead(besluit), notFoundException)
            null
        } catch (zgwErrorException: ZgwErrorException) {
            LOG.warning(BesluitOfNotificationNotRead(besluit), zgwErrorException)
            null
        } catch (brcRuntimeException: BrcRuntimeException) {
            LOG.warning(BesluitOfNotificationNotRead(besluit), brcRuntimeException)
            null
        } catch (processingException: ProcessingException) {
            LOG.warning(BesluitOfNotificationNotRead(besluit), processingException)
            null
        }
}
