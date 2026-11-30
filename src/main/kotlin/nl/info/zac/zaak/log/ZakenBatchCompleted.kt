/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.zaak.log

import nl.info.zac.log.LogEvent
import nl.info.zac.log.Outcome

@Suppress("LongParameterList")
class ZakenBatchCompleted(
    val batchOperation: ZaakBatchOperation,
    val zaakCount: Int,
    val failedCount: Int,
    val screenEventResourceId: String?,
    val outcome: Outcome,
    val durationMs: Long
) : LogEvent("Batch of zaken completed")
