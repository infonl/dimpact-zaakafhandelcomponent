/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.cmmn

import io.kotest.core.spec.style.BehaviorSpec
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.unmockkStatic
import io.mockk.verify
import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.search.IndexingService
import org.flowable.cmmn.engine.CmmnEngineConfiguration
import org.flowable.common.engine.impl.cfg.TransactionContext
import org.flowable.common.engine.impl.cfg.TransactionListener
import org.flowable.common.engine.impl.cfg.TransactionState
import org.flowable.common.engine.impl.context.Context
import org.flowable.common.engine.impl.interceptor.CommandContext
import org.flowable.task.service.impl.persistence.entity.TaskEntity

class CompleteTaskInterceptorTest : BehaviorSpec({
    val flowableHelper = mockk<FlowableHelper>()
    val indexingService = mockk<IndexingService>()
    val completeTaskInterceptor = CompleteTaskInterceptor(mockk<CmmnEngineConfiguration>())

    mockkObject(FlowableHelper)

    afterSpec {
        unmockkAll()
    }

    given("A CMMN taak that is completed without an authenticated user") {
        val taskEntity = mockk<TaskEntity> {
            every { id } returns "fakeTaskId"
        }
        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.indexeerService } returns indexingService
        every { indexingService.removeTaak("fakeTaskId") } just runs

        `when`("the completion of the taak is handled") {
            completeTaskInterceptor.handleCompleteTask(taskEntity)

            then(
                "the taak is removed from the search index, so that a completed taak does not appear in " +
                    "werklijsten and zoekresultaten"
            ) {
                verify(exactly = 1) {
                    indexingService.removeTaak("fakeTaskId")
                }
            }
        }
    }

    given("A CMMN taak that is completed in a Flowable transaction") {
        val taskEntity = mockk<TaskEntity> {
            every { id } returns "fakeTaskInTransactionId"
        }
        mockkStatic(Context::class)
        val transactionContext = mockk<TransactionContext>()
        val transactionListenerSlot = slot<TransactionListener>()
        every { Context.getTransactionContext() } returns transactionContext
        every {
            transactionContext.addTransactionListener(TransactionState.COMMITTED, capture(transactionListenerSlot))
        } returns Unit

        `when`("the completion of the taak is handled") {
            completeTaskInterceptor.handleCompleteTask(taskEntity)

            then(
                "the taak stays in the search index until Flowable commits, so that a reindex of its zaak that " +
                    "still reads the taak as open cannot add it back after it was removed"
            ) {
                verify(exactly = 0) {
                    indexingService.removeTaak("fakeTaskInTransactionId")
                }
            }
        }

        `when`("Flowable commits the completion") {
            every { FlowableHelper.getInstance() } returns flowableHelper
            every { flowableHelper.indexeerService } returns indexingService
            every { indexingService.removeTaak("fakeTaskInTransactionId") } just runs
            transactionListenerSlot.captured.execute(mockk<CommandContext>())
            unmockkStatic(Context::class)

            then("the taak is removed from the search index") {
                verify(exactly = 1) {
                    indexingService.removeTaak("fakeTaskInTransactionId")
                }
            }
        }
    }
})
