/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.admin.ZaaktypeConfigurationBeheerService
import nl.info.zac.event.EventingService
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Resource
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.event.FixedScreenEventResourceId
import nl.info.zac.websocket.event.ScreenEventType

/**
 * Brings the zaaktype configuration in line with a new or changed zaaktype.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class ZaaktypeChangeEventHandler @Inject constructor(
    private val zaaktypeConfigurationBeheerService: ZaaktypeConfigurationBeheerService,
    private val eventingService: EventingService
) : ChangeEventHandler {
    override val name = ChangeEventHandlerName.ZAAKTYPE

    override fun appliesTo(changeEvent: ChangeEvent) =
        changeEvent.resource == Resource.ZAAKTYPE &&
            (changeEvent.action == Action.CREATE || changeEvent.action == Action.UPDATE)

    override fun handle(changeEvent: ChangeEvent) = skipWhenResourceIsGone(changeEvent) {
        zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(changeEvent.resourceUrl)
        eventingService.send(
            ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated(FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES)
        )
    }
}
