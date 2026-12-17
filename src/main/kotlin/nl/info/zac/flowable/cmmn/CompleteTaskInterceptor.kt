/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.cmmn

import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.flowable.util.afterFlowableCommit
import org.flowable.cmmn.engine.CmmnEngineConfiguration
import org.flowable.cmmn.engine.impl.interceptor.DefaultCmmnIdentityLinkInterceptor
import org.flowable.task.service.impl.persistence.entity.TaskEntity

/**
 * Removes a completed CMMN taak from the search index once Flowable has committed the completion. A reindex of the
 * zaak that runs while the completion is not committed yet still reads the taak as open and indexes it again, so a
 * removal inside the transaction can be undone.
 */
class CompleteTaskInterceptor(cmmnEngineConfiguration: CmmnEngineConfiguration) :
    DefaultCmmnIdentityLinkInterceptor(cmmnEngineConfiguration) {

    override fun handleCompleteTask(task: TaskEntity) {
        super.handleCompleteTask(task)
        val taskId = task.id
        afterFlowableCommit { FlowableHelper.getInstance().indexeerService.removeTaak(taskId) }
    }
}
