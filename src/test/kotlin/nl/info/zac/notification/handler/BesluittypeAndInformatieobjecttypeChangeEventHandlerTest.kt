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
import nl.info.zac.event.EventingService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.websocket.event.FixedScreenEventResourceId
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import java.net.URI

class BesluittypeAndInformatieobjecttypeChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val ztcClientService = mockk<ZtcClientService>()
    val eventingService = mockk<EventingService>()
    val besluittypeAndInformatieobjecttypeChangeEventHandler =
        BesluittypeAndInformatieobjecttypeChangeEventHandler(ztcClientService, eventingService)
    val besluittypeUrl = URI("https://example.com/catalogi/api/v1/besluittypen/fakeBesluittypeUuid")
    val informatieobjecttypeUrl = URI("https://example.com/catalogi/api/v1/informatieobjecttypen/fakeUuid")

    given("A change event that updates a besluittype") {
        val changeEvent = createChangeEvent(
            channel = Channel.BESLUITTYPEN,
            resource = Resource.BESLUITTYPE,
            action = Action.UPDATE,
            resourceUrl = besluittypeUrl
        )
        every { ztcClientService.invalidateBesluittype(besluittypeUrl, isDeleted = false) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled") {
            besluittypeAndInformatieobjecttypeChangeEventHandler.handle(changeEvent)

            then(
                """
                only that besluittype is removed from the ZTC caches, so that a changed einde geldigheid is not kept in
                the cache, and the screens that show zaaktype configurations are told to read them again
                """
            ) {
                verify(exactly = 1) {
                    ztcClientService.invalidateBesluittype(besluittypeUrl, isDeleted = false)
                    eventingService.send(any<ScreenEvent>())
                    eventingService.send(
                        ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated(FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES)
                    )
                }
            }
        }
    }

    given("A change event that deletes a besluittype") {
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

    given("A change event that deletes an informatieobjecttype") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTTYPEN,
            resource = Resource.INFORMATIEOBJECTTYPE,
            action = Action.DELETE,
            resourceUrl = informatieobjecttypeUrl
        )
        every { ztcClientService.invalidateInformatieobjecttype(informatieobjecttypeUrl) } just Runs
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled") {
            besluittypeAndInformatieobjecttypeChangeEventHandler.handle(changeEvent)

            then(
                """
                only that informatieobjecttype is removed from the ZTC caches, so that the deleted informatieobjecttype
                is not kept in the cache, and the screens that show zaaktype configurations are told to read them again
                """
            ) {
                verify(exactly = 1) {
                    ztcClientService.invalidateInformatieobjecttype(informatieobjecttypeUrl)
                    eventingService.send(
                        ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated(FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES)
                    )
                }
            }
        }
    }
})
