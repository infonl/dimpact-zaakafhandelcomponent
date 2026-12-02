/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.util

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import org.flowable.common.engine.impl.cfg.TransactionContext
import org.flowable.common.engine.impl.cfg.TransactionListener
import org.flowable.common.engine.impl.cfg.TransactionState
import org.flowable.common.engine.impl.context.Context
import org.flowable.common.engine.impl.interceptor.CommandContext

class AfterFlowableCommitTest : BehaviorSpec({
    given("a Flowable command with a transaction") {
        mockkStatic(Context::class)
        val transactionContext = mockk<TransactionContext>()
        val transactionListenerSlot = slot<TransactionListener>()
        every { Context.getTransactionContext() } returns transactionContext
        every {
            transactionContext.addTransactionListener(TransactionState.COMMITTED, capture(transactionListenerSlot))
        } returns Unit
        var runs = 0

        `when`("an action is registered to run after the commit") {
            afterFlowableCommit { runs++ }

            then("it does not run before Flowable commits") {
                runs shouldBe 0
            }
        }

        `when`("Flowable commits the transaction") {
            transactionListenerSlot.captured.execute(mockk<CommandContext>())
            unmockkStatic(Context::class)

            then("the action runs") {
                runs shouldBe 1
            }
        }
    }

    given("no Flowable command") {
        var runs = 0

        `when`("an action is registered to run after the commit") {
            afterFlowableCommit { runs++ }

            then("it runs at once, because there is no transaction to wait for") {
                runs shouldBe 1
            }
        }
    }
})
