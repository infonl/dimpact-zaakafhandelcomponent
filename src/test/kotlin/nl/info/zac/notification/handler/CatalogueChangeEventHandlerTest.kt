/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.admin.ZaaktypeConfigurationBeheerService
import nl.info.zac.event.EventingService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.websocket.event.ScreenEvent
import java.net.URI

class CatalogueChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val zaaktypeConfigurationBeheerService = mockk<ZaaktypeConfigurationBeheerService>()
    val ztcClientService = mockk<ZtcClientService>()
    val eventingService = mockk<EventingService>()
    val zaaktypeChangeEventHandler = ZaaktypeChangeEventHandler(zaaktypeConfigurationBeheerService, eventingService)
    val besluittypeAndInformatieobjecttypeChangeEventHandler =
        BesluittypeAndInformatieobjecttypeChangeEventHandler(ztcClientService, eventingService)

    given("A change event that updates a zaaktype") {
        val zaaktypeUrl = URI("https://example.com/catalogi/api/v1/zaaktypen/fakeZaaktypeUuid")
        val changeEvent = createChangeEvent(
            channel = Channel.ZAAKTYPEN,
            resource = Resource.ZAAKTYPE,
            action = Action.UPDATE,
            resourceUrl = zaaktypeUrl
        )
        every { zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled twice") {
            zaaktypeChangeEventHandler.handle(changeEvent)
            zaaktypeChangeEventHandler.handle(changeEvent)

            then("the zaaktype configuration is brought in line with the zaaktype, which is the same twice") {
                verify(exactly = 2) {
                    zaaktypeConfigurationBeheerService.updateZaaktypeConfiguration(zaaktypeUrl)
                    eventingService.send(any<ScreenEvent>())
                }
            }
        }
    }

    given("A change event that deletes a besluittype") {
        val besluittypeUrl = URI("https://example.com/catalogi/api/v1/besluittypen/fakeBesluittypeUuid")
        val changeEvent = createChangeEvent(
            channel = Channel.BESLUITTYPEN,
            resource = Resource.BESLUITTYPE,
            action = Action.DELETE,
            resourceUrl = besluittypeUrl
        )
        every { ztcClientService.invalidateBesluittype(besluittypeUrl, true) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled twice") {
            besluittypeAndInformatieobjecttypeChangeEventHandler.handle(changeEvent)
            besluittypeAndInformatieobjecttypeChangeEventHandler.handle(changeEvent)

            then("the besluittype is removed from the cache, which is the same twice") {
                verify(exactly = 2) { ztcClientService.invalidateBesluittype(besluittypeUrl, true) }
            }
        }
    }

    given("A change event that updates an informatieobjecttype") {
        val informatieobjecttypeUrl = URI("https://example.com/catalogi/api/v1/informatieobjecttypen/fakeUuid")
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTTYPEN,
            resource = Resource.INFORMATIEOBJECTTYPE,
            action = Action.UPDATE,
            resourceUrl = informatieobjecttypeUrl
        )
        every { ztcClientService.invalidateInformatieobjecttype(informatieobjecttypeUrl) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled twice") {
            besluittypeAndInformatieobjecttypeChangeEventHandler.handle(changeEvent)
            besluittypeAndInformatieobjecttypeChangeEventHandler.handle(changeEvent)

            then("the informatieobjecttype is removed from the cache, which is the same twice") {
                verify(exactly = 2) { ztcClientService.invalidateInformatieobjecttype(informatieobjecttypeUrl) }
            }
        }
    }
})
