/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import nl.info.client.zgw.brc.BrcClientService
import nl.info.zac.event.EventingService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.NotificationEchoCorrelation
import nl.info.zac.notification.RecordedWrite
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import java.net.URI
import java.util.UUID

class ScreenEventChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val eventingService = mockk<EventingService>()
    val notificationEchoCorrelation = mockk<NotificationEchoCorrelation>()
    val brcClientService = mockk<BrcClientService>()
    val screenEventChangeEventHandler =
        ScreenEventChangeEventHandler(eventingService, notificationEchoCorrelation, brcClientService)
    val zaakUUID = UUID.randomUUID()
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUUID")
    val documentUrl = URI("https://example.com/documenten/api/v1/enkelvoudiginformatieobjecten/${UUID.randomUUID()}")

    given("A change event that updates a zaak that no user of ZAC changed") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.UPDATE,
            resourceUrl = zaakUrl
        )
        every { notificationEchoCorrelation.matchNotification(zaakUrl, Action.UPDATE, any()) } returns null
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled twice") {
            screenEventChangeEventHandler.handle(changeEvent)
            screenEventChangeEventHandler.handle(changeEvent)

            then("the screens that show the zaak are told twice to read it again, which shows them the same zaak") {
                verify(atLeast = 2) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }

    given("A change event that echoes a change of a zaak that a user made through ZAC") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.UPDATE,
            resourceUrl = zaakUrl
        )
        val recordedWrite = mockk<RecordedWrite>()
        val screenEvents = mutableListOf<ScreenEvent>()
        every {
            notificationEchoCorrelation.matchNotification(zaakUrl, Action.UPDATE, changeEvent.creationDateTime.toInstant())
        } returns recordedWrite
        every { recordedWrite.actorUsername } returns "fakeUsername"
        every { recordedWrite.originTabId } returns "fakeTabId"
        every { recordedWrite.isSentDirectly(any()) } returns false
        every { eventingService.send(capture(screenEvents)) } just Runs

        `when`("it is handled") {
            screenEventChangeEventHandler.handle(changeEvent)

            then("its screen event names the user who made the change, not the functionele gebruiker") {
                screenEvents.filter { it.objectType == ScreenEventType.ZAAK }.map { it.actorUsername } shouldBe
                    listOf("fakeUsername")
            }

            and("its screen event names the tab that made the change, so that this tab does not get it again") {
                screenEvents.filter { it.objectType == ScreenEventType.ZAAK }.map { it.originTabId } shouldBe
                    listOf("fakeTabId")
            }
        }
    }

    given("A change event that echoes a change of a zaak for which ZAC already sent the zaak event itself") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.UPDATE,
            resourceUrl = zaakUrl
        )
        val recordedWrite = mockk<RecordedWrite>()
        every {
            notificationEchoCorrelation.matchNotification(zaakUrl, Action.UPDATE, changeEvent.creationDateTime.toInstant())
        } returns recordedWrite
        every { recordedWrite.isSentDirectly(ScreenEventType.ZAAK.updated(zaakUUID)) } returns true

        `when`("it is handled") {
            screenEventChangeEventHandler.handle(changeEvent)

            then("the zaak event is not sent a second time") {
                verify(exactly = 0) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }

    given("A change event that deletes a zaak") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.DELETE,
            resourceUrl = zaakUrl
        )
        every { notificationEchoCorrelation.matchNotification(zaakUrl, Action.DELETE, any()) } returns null
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled") {
            screenEventChangeEventHandler.handle(changeEvent)

            then("the screens that show the zaak are told about it") {
                verify(exactly = 1) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }

    given("A change event that creates a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.CREATE,
            resourceUrl = documentUrl
        )
        every { notificationEchoCorrelation.matchNotification(documentUrl, Action.CREATE, any()) } returns null

        `when`("it is handled") {
            screenEventChangeEventHandler.handle(changeEvent)

            then("no screen event is sent, because no screen can show a document that did not exist yet") {
                verify(exactly = 0) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }

    given("A change event that deletes a document") {
        val changeEvent = createChangeEvent(
            channel = Channel.INFORMATIEOBJECTEN,
            resource = Resource.INFORMATIEOBJECT,
            action = Action.DELETE,
            resourceUrl = documentUrl
        )
        every { notificationEchoCorrelation.matchNotification(documentUrl, Action.DELETE, any()) } returns null
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("it is handled") {
            screenEventChangeEventHandler.handle(changeEvent)

            then("the screens that show the document are told about it") {
                verify(exactly = 1) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }
})
