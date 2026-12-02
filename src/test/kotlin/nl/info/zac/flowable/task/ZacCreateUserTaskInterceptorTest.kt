/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.task

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.zac.event.EventingService
import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.flowable.task.ZacCreateUserTaskInterceptor.Companion.VAR_PROCESS_OWNER
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.search.IndexingService
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.exception.ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException
import org.flowable.common.engine.impl.cfg.TransactionContext
import org.flowable.common.engine.impl.cfg.TransactionListener
import org.flowable.common.engine.impl.cfg.TransactionState
import org.flowable.common.engine.impl.context.Context
import org.flowable.common.engine.impl.interceptor.CommandContext
import org.flowable.engine.interceptor.CreateUserTaskAfterContext
import org.flowable.engine.interceptor.CreateUserTaskBeforeContext
import org.flowable.task.service.impl.persistence.entity.TaskEntity
import java.util.UUID

class ZacCreateUserTaskInterceptorTest : BehaviorSpec({
    val flowableHelper = mockk<FlowableHelper>()
    val eventingService = mockk<EventingService>()
    val indexingService = mockk<IndexingService>()
    val zrcClientService = mockk<ZrcClientService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()

    val zacCreateUserTaskInterceptor = ZacCreateUserTaskInterceptor()

    mockkObject(FlowableHelper)
    mockkStatic(Context::class)

    afterSpec {
        unmockkAll()
    }

    given("a user task that is about to be created in a process with an owner") {
        val createUserTaskBeforeContext = mockk<CreateUserTaskBeforeContext>()
        every { createUserTaskBeforeContext.execution.getVariable(VAR_PROCESS_OWNER) } returns "fakeOwner"
        every { createUserTaskBeforeContext.owner = "fakeOwner" } returns Unit

        `when`("the interceptor is called before the user task is created") {
            zacCreateUserTaskInterceptor.beforeCreateUserTask(createUserTaskBeforeContext)

            then("the owner of the process becomes the owner of the user task") {
                verify(exactly = 1) { createUserTaskBeforeContext.owner = "fakeOwner" }
            }
        }
    }

    given("a user task that is about to be created in a process without an owner") {
        val createUserTaskBeforeContext = mockk<CreateUserTaskBeforeContext>()
        every { createUserTaskBeforeContext.execution.getVariable(VAR_PROCESS_OWNER) } returns null

        `when`("the interceptor is called before the user task is created") {
            zacCreateUserTaskInterceptor.beforeCreateUserTask(createUserTaskBeforeContext)

            then("no owner is set on the user task") {
                verify(exactly = 0) { createUserTaskBeforeContext.owner = any() }
            }
        }
    }

    given("a user task that has been created in a process of a zaak") {
        val zaakUuid = UUID.randomUUID()
        val createUserTaskAfterContext = mockk<CreateUserTaskAfterContext>()
        val transactionContext = mockk<TransactionContext>()
        val transactionListenerSlot = slot<TransactionListener>()
        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.indexeerService } returns indexingService
        every { Context.getTransactionContext() } returns transactionContext
        every {
            transactionContext.addTransactionListener(TransactionState.COMMITTED, capture(transactionListenerSlot))
        } returns Unit
        every { createUserTaskAfterContext.execution.parent.getVariable(VAR_ZAAK_UUID) } returns zaakUuid
        every { createUserTaskAfterContext.taskEntity.id } returns "fakeTaskId"
        every { createUserTaskAfterContext.taskEntity.assignee } returns null
        every { indexingService.addOrUpdateTaak("fakeTaskId") } returns Unit

        `when`("the interceptor is called after the user task is created, but before the Flowable commit") {
            zacCreateUserTaskInterceptor.afterCreateUserTask(createUserTaskAfterContext)

            then(
                """
                the user task is indexed, but no zaak taken screen event is sent yet, so that the zaak page never
                reloads its taken before the user task exists for it
                """
            ) {
                verify(exactly = 1) { indexingService.addOrUpdateTaak("fakeTaskId") }
                verify(exactly = 0) { eventingService.send(any<ScreenEvent>()) }
            }

            and("no access to the zaak is granted, since the user task has no assignee") {
                verify(exactly = 0) {
                    zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(any(), any(), any())
                }
            }
        }

        `when`("the Flowable transaction is committed") {
            val screenEventSlot = slot<ScreenEvent>()
            every { flowableHelper.eventingService } returns eventingService
            every { eventingService.send(capture(screenEventSlot)) } returns Unit

            zacCreateUserTaskInterceptor.afterCreateUserTask(createUserTaskAfterContext)
            transactionListenerSlot.captured.execute(mockk<CommandContext>())

            then("a zaak taken screen event for the zaak is sent") {
                with(screenEventSlot.captured) {
                    objectType shouldBe ScreenEventType.ZAAK_TAKEN
                    objectId.resource shouldBe zaakUuid.toString()
                }
            }
        }
    }

    given("a user task of a zaak that the process model assigned to a medewerker") {
        val zaak = createZaak()
        val createUserTaskAfterContext = mockk<CreateUserTaskAfterContext>()
        val taskEntity = mockk<TaskEntity>()
        val transactionContext = mockk<TransactionContext>()
        val transactionListenerSlot = slot<TransactionListener>()
        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.indexeerService } returns indexingService
        every { Context.getTransactionContext() } returns transactionContext
        every {
            transactionContext.addTransactionListener(TransactionState.COMMITTED, capture(transactionListenerSlot))
        } returns Unit
        every { createUserTaskAfterContext.execution.parent.getVariable(VAR_ZAAK_UUID) } returns zaak.uuid
        every { createUserTaskAfterContext.taskEntity } returns taskEntity
        every { taskEntity.id } returns "fakeTaskId"
        every { taskEntity.assignee } returns "fakeAssignee"
        every { indexingService.addOrUpdateTaak("fakeTaskId") } returns Unit
        every { flowableHelper.zrcClientService } returns zrcClientService
        every { flowableHelper.zaakspecifiekeAutorisatieService } returns zaakspecifiekeAutorisatieService
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak

        `when`("the interceptor is called after the user task is created, but before the Flowable commit") {
            every {
                zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                    zaak = zaak,
                    medewerkerId = "fakeAssignee",
                    task = taskEntity
                )
            } returns true

            zacCreateUserTaskInterceptor.afterCreateUserTask(createUserTaskAfterContext)

            then(
                """
                the medewerker is granted access to the zaak within the Flowable transaction, with the user task to
                record the grant on, so that the user task is never committed with a behandelaar without access
                """
            ) {
                verify(exactly = 1) {
                    zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                        zaak = zaak,
                        medewerkerId = "fakeAssignee",
                        task = taskEntity
                    )
                }
            }
        }
    }

    given("a user task of a zaak whose zaaktype does not define the zaakspecifiek geautoriseerde medewerker roltype") {
        val zaak = createZaak()
        val createUserTaskAfterContext = mockk<CreateUserTaskAfterContext>()
        val taskEntity = mockk<TaskEntity>()
        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.zrcClientService } returns zrcClientService
        every { flowableHelper.zaakspecifiekeAutorisatieService } returns zaakspecifiekeAutorisatieService
        every { createUserTaskAfterContext.execution.parent.getVariable(VAR_ZAAK_UUID) } returns zaak.uuid
        every { createUserTaskAfterContext.taskEntity } returns taskEntity
        every { taskEntity.assignee } returns "fakeAssignee"
        every { zrcClientService.readZaak(zaak.uuid) } returns zaak
        every {
            zaakspecifiekeAutorisatieService.grantZaakspecifiekeAutorisatieToTaakbehandelaar(
                zaak = zaak,
                medewerkerId = "fakeAssignee",
                task = taskEntity
            )
        } throws ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException("fakeMessage")

        `when`("the interceptor is called after the user task is created, but before the Flowable commit") {
            val roltypeNotFoundException = shouldThrow<ZaakspecifiekGeautoriseerdeMedewerkerRoltypeNotFoundException> {
                zacCreateUserTaskInterceptor.afterCreateUserTask(createUserTaskAfterContext)
            }

            then(
                """
                the exception reaches Flowable, which rolls back the creation of the user task, so that the user task
                is never committed with a behandelaar without access to the zaak
                """
            ) {
                roltypeNotFoundException.message shouldBe "fakeMessage"
            }
        }
    }
})
