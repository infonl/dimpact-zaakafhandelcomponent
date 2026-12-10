/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

@Suppress("LongParameterList")
class UnitOfWorkCompleted(
    val unitOfWorkType: UnitOfWorkType,
    val outcome: Outcome,
    val durationMs: Long,
    val zacVersion: String?,
    val httpMethod: String?,
    val path: String?,
    val httpStatus: Int?,
    val jobHandlerType: String?,
    val cdiEventType: String?,
    val events: List<String>
) : LogEvent("Unit of work completed")
