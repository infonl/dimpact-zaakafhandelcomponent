/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.task

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import nl.info.zac.event.EventingService
import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.event.ScreenEventId
import nl.info.zac.screenevent.event.ScreenEventType
import org.flowable.common.engine.api.FlowableObjectNotFoundException
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType
import org.flowable.common.engine.api.delegate.event.FlowableEntityEvent
import org.flowable.common.engine.impl.cfg.TransactionContext
import org.flowable.common.engine.impl.cfg.TransactionListener
import org.flowable.common.engine.impl.cfg.TransactionState
import org.flowable.common.engine.impl.context.Context
import org.flowable.common.engine.impl.interceptor.CommandContext
import org.flowable.common.engine.impl.persistence.entity.Entity
import org.flowable.task.service.impl.persistence.entity.TaskEntity
import java.util.UUID

class TaskEndedScreenEventListenerTest : BehaviorSpec({
    val flowableHelper = mockk<FlowableHelper>()
    val eventingService = mockk<EventingService>()
    val sentEvents = mutableListOf<ScreenEvent>()

    beforeSpec {
        mockkObject(FlowableHelper)
        mockkStatic(Context::class)
    }

    fun stubSending() {
        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.eventingService } returns eventingService
        every { eventingService.send(capture(sentEvents)) } returns Unit
    }

    afterSpec {
        unmockkAll()
    }

    fun entityEvent(type: FlowableEngineEventType, entity: Entity) =
        mockk<FlowableEntityEvent>().also {
            every { it.type } returns type
            every { it.entity } returns entity
        }

    fun startCommand(): MutableList<TransactionListener> {
        val attributes = mutableMapOf<String, Any>()
        val commandContext = mockk<CommandContext>()
        every { commandContext.getAttribute(any()) } answers { attributes[firstArg()] }
        every { commandContext.addAttribute(any(), any()) } answers { attributes[firstArg()] = secondArg() }
        every { Context.getCommandContext() } returns commandContext
        val transactionContext = mockk<TransactionContext>()
        val committedListeners = mutableListOf<TransactionListener>()
        every {
            transactionContext.addTransactionListener(TransactionState.COMMITTED, capture(committedListeners))
        } returns Unit
        every { Context.getTransactionContext() } returns transactionContext
        return committedListeners
    }

    given("an open task of a zaak that is terminated, so that Flowable completes and deletes the task") {
        val zaakUuid = UUID.randomUUID()
        val task = mockk<TaskEntity>()
        every { task.id } returns "fakeTaskId"
        every { task.getVariable(VAR_ZAAK_UUID) } returns zaakUuid
        val committedListeners = startCommand()
        val listener = TaskEndedScreenEventListener()

        `when`("Flowable dispatches the completion and the deletion of the task") {
            sentEvents.clear()
            listener.onEvent(entityEvent(FlowableEngineEventType.TASK_COMPLETED, task))
            listener.onEvent(entityEvent(FlowableEngineEventType.ENTITY_DELETED, task))

            then("no event is sent before Flowable commits, so that no client reads the task before it ended") {
                sentEvents.shouldBeEmpty()
            }
        }

        `when`("Flowable commits the transaction") {
            stubSending()
            committedListeners.forEach { it.execute(mockk()) }

            then("the task and the taken of its zaak are announced as updated, once") {
                sentEvents.map { it.objectType to it.objectId } shouldBe listOf(
                    ScreenEventType.TAAK to ScreenEventId("fakeTaskId", null),
                    ScreenEventType.ZAAK_TAKEN to ScreenEventId(zaakUuid.toString(), null)
                )
            }
        }
    }

    given("a task whose case is already gone when the task is deleted") {
        val task = mockk<TaskEntity>()
        every { task.id } returns "fakeOrphanTaskId"
        every { task.getVariable(VAR_ZAAK_UUID) } throws FlowableObjectNotFoundException("fakeNoScope")
        val committedListeners = startCommand()

        `when`("Flowable deletes the task and commits") {
            sentEvents.clear()
            TaskEndedScreenEventListener().onEvent(entityEvent(FlowableEngineEventType.ENTITY_DELETED, task))
            stubSending()
            committedListeners.forEach { it.execute(mockk()) }

            then("only the task is announced as updated") {
                sentEvents.map { it.objectType } shouldBe listOf(ScreenEventType.TAAK)
            }
        }
    }

    given("a task whose case no longer has the zaak variable when the task is deleted") {
        val task = mockk<TaskEntity>()
        every { task.id } returns "fakeTaskWithoutZaakId"
        every { task.getVariable(VAR_ZAAK_UUID) } returns null
        val committedListeners = startCommand()

        `when`("Flowable deletes the task and commits") {
            sentEvents.clear()
            TaskEndedScreenEventListener().onEvent(entityEvent(FlowableEngineEventType.ENTITY_DELETED, task))
            stubSending()
            committedListeners.forEach { it.execute(mockk()) }

            then("only the task is announced as updated") {
                sentEvents.map { it.objectType } shouldBe listOf(ScreenEventType.TAAK)
            }
        }
    }

    given("an entity that is not a task") {
        val entity = mockk<Entity>()

        `when`("Flowable deletes it") {
            sentEvents.clear()
            TaskEndedScreenEventListener().onEvent(entityEvent(FlowableEngineEventType.ENTITY_DELETED, entity))

            then("nothing is announced") {
                sentEvents.shouldBeEmpty()
            }
        }
    }
})
