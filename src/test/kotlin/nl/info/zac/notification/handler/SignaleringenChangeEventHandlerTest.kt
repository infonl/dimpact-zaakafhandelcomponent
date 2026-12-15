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
import jakarta.ws.rs.NotFoundException
import nl.info.test.org.flowable.task.api.createTestTask
import nl.info.zac.event.EventingService
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.NotificationEchoCorrelation
import nl.info.zac.notification.RecordedWrite
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.signalering.SignaleringService
import nl.info.zac.signalering.event.SignaleringEvent
import nl.info.zac.signalering.model.SignaleringSubject
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.signalering.model.SignaleringVerzondenZoekParameters
import nl.info.zac.signalering.model.SignaleringZoekParameters
import nl.info.zac.task.TaskService
import java.net.URI
import java.util.UUID

class SignaleringenChangeEventHandlerTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val signaleringService = mockk<SignaleringService>()
    val taskService = mockk<TaskService>()
    val eventingService = mockk<EventingService>()
    val notificationEchoCorrelation = mockk<NotificationEchoCorrelation>()
    val signaleringenChangeEventHandler = SignaleringenChangeEventHandler(
        signaleringService,
        taskService,
        eventingService,
        notificationEchoCorrelation
    )
    val zaakUUID = UUID.randomUUID()
    val zaakUrl = URI("https://example.com/zaken/api/v1/zaken/$zaakUUID")

    given("A change event that creates a rol on a zaak") {
        every { notificationEchoCorrelation.findWrite(any(), any(), any()) } returns null
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { eventingService.send(any<SignaleringEvent<*>>()) } just Runs

        `when`("it is handled twice") {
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

    given("A change event that deletes a zaak with a taak") {
        every { notificationEchoCorrelation.findWrite(any(), any(), any()) } returns null
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ZAAK,
            action = Action.DELETE,
            resourceUrl = zaakUrl
        )
        val task = createTestTask(id = "fakeTaskId")
        val signaleringZoekParameters = mutableListOf<SignaleringZoekParameters>()
        val signaleringVerzondenZoekParameters = mutableListOf<SignaleringVerzondenZoekParameters>()
        every { signaleringService.deleteSignaleringen(capture(signaleringZoekParameters)) } returns 2
        every { signaleringService.deleteSignaleringVerzonden(capture(signaleringVerzondenZoekParameters)) } returns true
        every { taskService.listTasksForZaak(zaakUUID) } returns listOf(task)

        `when`("it is handled") {
            signaleringenChangeEventHandler.handle(changeEvent)

            then("the signaleringen and the 'verzonden' records of the zaak and of its taak are deleted") {
                signaleringZoekParameters.map { it.subjecttype to it.subject } shouldBe listOf(
                    SignaleringSubject.ZAAK to zaakUUID.toString(),
                    SignaleringSubject.TAAK to "fakeTaskId"
                )
                signaleringVerzondenZoekParameters.map { it.subjecttype to it.subject } shouldBe listOf(
                    SignaleringSubject.ZAAK to zaakUUID.toString(),
                    SignaleringSubject.TAAK to "fakeTaskId"
                )
            }
        }
    }

    given("A change event that deletes a rol of an existing zaak") {
        every { notificationEchoCorrelation.findWrite(any(), any(), any()) } returns null
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.DELETE,
            resourceUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every { signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID) } returns 1

        `when`("it is handled") {
            signaleringenChangeEventHandler.handle(changeEvent)

            then("the zaak signaleringen of users who are no longer behandelaar of the zaak are deleted") {
                verify(exactly = 1) { signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID) }
            }
        }
    }

    given("A change event that deletes a rol of a zaak that no longer exists") {
        every { notificationEchoCorrelation.findWrite(any(), any(), any()) } returns null
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.DELETE,
            resourceUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        every {
            signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID)
        } throws NotFoundException("fakeNotFound")

        `when`("it is handled") {
            signaleringenChangeEventHandler.handle(changeEvent)

            then("it succeeds without deleting signaleringen, because the zaak and its signaleringen are gone") {
                verify(exactly = 1) { signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID) }
            }
        }
    }

    given("A change event that creates the behandelaar rol that a user created through ZAC") {
        val rolUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}")
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.CREATE,
            resourceUrl = rolUrl,
            mainResourceUrl = zaakUrl
        )
        val recordedWrite = mockk<RecordedWrite>()
        val signaleringEvents = mutableListOf<SignaleringEvent<*>>()
        every {
            notificationEchoCorrelation.findWrite(rolUrl, Action.CREATE, changeEvent.creationDateTime.toInstant())
        } returns recordedWrite
        every { recordedWrite.actorUsername } returns "fakeUsername"
        every { eventingService.send(capture(signaleringEvents)) } just Runs

        `when`("it is handled") {
            signaleringenChangeEventHandler.handle(changeEvent)

            then(
                """
                the zaak op naam signalering event names that user, so that a user who assigns a zaak to themselves
                is not signalled
                """
            ) {
                signaleringEvents.map { it.objectType to it.actor } shouldBe
                    listOf(SignaleringType.Type.ZAAK_OP_NAAM to "fakeUsername")
            }

            and("it does not use up the write, so that the screen event handler still matches it") {
                verify(exactly = 0) { notificationEchoCorrelation.matchNotification(any(), any(), any()) }
            }
        }
    }

    given("A change event that creates a behandelaar rol that ZAC did not write") {
        val changeEvent = createChangeEvent(
            channel = Channel.ZAKEN,
            resource = Resource.ROL,
            action = Action.CREATE,
            resourceUrl = URI("https://example.com/zaken/api/v1/rollen/${UUID.randomUUID()}"),
            mainResourceUrl = zaakUrl
        )
        val signaleringEvents = mutableListOf<SignaleringEvent<*>>()
        every { notificationEchoCorrelation.findWrite(any(), any(), any()) } returns null
        every { eventingService.send(capture(signaleringEvents)) } just Runs

        `when`("it is handled") {
            signaleringenChangeEventHandler.handle(changeEvent)

            then("the zaak op naam signalering event has no actor, so that the behandelaar is still signalled") {
                signaleringEvents.map { it.objectType to it.actor } shouldBe
                    listOf(SignaleringType.Type.ZAAK_OP_NAAM to null)
            }
        }
    }
})
