/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.util

import org.flowable.common.engine.impl.cfg.TransactionState
import org.flowable.common.engine.impl.context.Context

/**
 * Runs [action] once Flowable has committed the transaction of the current command, and not at all when it rolls
 * back, so that a client that reads the data again on a screen event reads the new data. Outside a Flowable command
 * it runs at once.
 */
fun afterFlowableCommit(action: () -> Unit) {
    Context.getTransactionContext()?.addTransactionListener(TransactionState.COMMITTED) { action() } ?: action()
}
