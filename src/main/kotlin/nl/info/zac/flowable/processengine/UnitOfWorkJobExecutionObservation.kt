/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.processengine

import nl.info.zac.log.UnitOfWork
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger
import org.flowable.job.api.JobInfo
import org.flowable.job.service.impl.asyncexecutor.JobExecutionObservation

/**
 * Runs one Flowable job as a unit of work, so that it writes one record with the log events of the job. Flowable
 * calls [start] and [stop] around the job on the thread that runs it.
 */
class UnitOfWorkJobExecutionObservation(private val jobInfo: JobInfo) : JobExecutionObservation {
    private var unitOfWork: UnitOfWork? = null
    private var executionThrowable: Throwable? = null

    override fun start() {
        val jobHandlerType = jobInfo.jobHandlerType
        unitOfWork = ZacLogger.startUnitOfWork(UnitOfWorkType.FLOWABLE_JOB).apply {
            this.jobHandlerType = jobHandlerType
        }
    }

    override fun stop() {
        unitOfWork?.let { ZacLogger.completeUnitOfWork(unitOfWork = it, throwable = executionThrowable) }
        unitOfWork = null
    }

    override fun lockScope() = JobExecutionObservation.Scope {}

    override fun lockError(throwable: Throwable?) {
        unitOfWork?.caughtFailure = throwable
    }

    override fun executionScope() = JobExecutionObservation.Scope {}

    override fun executionError(throwable: Throwable?) {
        executionThrowable = throwable
    }
}
