/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.event.EventingService
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Resource
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.event.FixedScreenEventResourceId
import nl.info.zac.websocket.event.ScreenEventType

/**
 * Removes a changed besluittype or informatieobjecttype from the ZTC caches.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class BesluittypeAndInformatieobjecttypeChangeEventHandler @Inject constructor(
    private val ztcClientService: ZtcClientService,
    private val eventingService: EventingService
) : ChangeEventHandler {
    override val name = ChangeEventHandlerName.BESLUITTYPE_AND_INFORMATIEOBJECTTYPE

    override fun appliesTo(changeEvent: ChangeEvent) =
        changeEvent.resource == Resource.BESLUITTYPE || changeEvent.resource == Resource.INFORMATIEOBJECTTYPE

    override fun handle(changeEvent: ChangeEvent) {
        if (changeEvent.resource == Resource.BESLUITTYPE) {
            ztcClientService.invalidateBesluittype(
                besluittypeURI = changeEvent.resourceUrl,
                isDeleted = changeEvent.action == Action.DELETE
            )
        } else {
            ztcClientService.invalidateInformatieobjecttype(changeEvent.resourceUrl)
        }
        eventingService.send(
            ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated(FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES)
        )
    }
}
