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
import nl.info.zac.event.EventingService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.NotificationEchoCorrelation
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.signalering.SignaleringService
import nl.info.zac.signalering.event.SignaleringEvent
import nl.info.zac.task.TaskService
import nl.info.zac.websocket.event.ScreenEvent
import java.net.URI
import java.util.UUID

class SignaleringenAndScreenEventChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val signaleringService = mockk<SignaleringService>()
    val taskService = mockk<TaskService>()
    val eventingService = mockk<EventingService>()
    val notificationEchoCorrelation = mockk<NotificationEchoCorrelation>()
    val signaleringenChangeEventHandler = SignaleringenChangeEventHandler(signaleringService, taskService, eventingService)
    val screenEventChangeEventHandler = ScreenEventChangeEventHandler(eventingService, notificationEchoCorrelation, mockk())

    given("A change event that creates a rol on a zaak") {
        val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}")
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { eventingService.send(any<SignaleringEvent<*>>()) } just Runs

        `when`("the signaleringen handler handles it twice") {
            signaleringenChangeEventHandler.handle(changeEvent)
            signaleringenChangeEventHandler.handle(changeEvent)

            then(
                """
                it sends the same signalering event both times, of which the observer sends the e-mail once, because
                both are about the same rol
                """
            ) {
                verify(exactly = 2) { eventingService.send(any<SignaleringEvent<*>>()) }
            }
        }
    }

    given("A change event that updates a zaak that no user of ZAC changed") {
        val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}")
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.UPDATE,
            resourceUrl = zaakUrl
        )
        every { notificationEchoCorrelation.matchNotification(zaakUrl, Action.UPDATE, any()) } returns null
        every { eventingService.send(any<ScreenEvent>()) } just Runs

        `when`("the screen event handler handles it twice") {
            screenEventChangeEventHandler.handle(changeEvent)
            screenEventChangeEventHandler.handle(changeEvent)

            then("the screens that show the zaak are told twice to read it again, which shows them the same zaak") {
                verify(atLeast = 2) { eventingService.send(any<ScreenEvent>()) }
            }
        }
    }
})
