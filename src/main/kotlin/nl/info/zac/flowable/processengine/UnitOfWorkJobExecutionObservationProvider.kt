/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.processengine

import org.flowable.job.api.JobInfo
import org.flowable.job.service.impl.asyncexecutor.JobExecutionObservationProvider

class UnitOfWorkJobExecutionObservationProvider : JobExecutionObservationProvider {
    override fun create(jobInfo: JobInfo) = UnitOfWorkJobExecutionObservation(jobInfo)
}
