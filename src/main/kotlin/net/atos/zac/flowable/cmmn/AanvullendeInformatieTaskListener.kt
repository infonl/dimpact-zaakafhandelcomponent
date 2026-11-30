/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package net.atos.zac.flowable.cmmn

import net.atos.zac.flowable.cmmn.log.AanvullendeInformatieTaskEventReceived
import net.atos.zac.flowable.cmmn.log.ZaakStatusChangeStarted
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.zac.configuration.ConfigurationService.Companion.STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE
import nl.info.zac.configuration.ConfigurationService.Companion.STATUSTYPE_OMSCHRIJVING_INTAKE
import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.flowable.processengine.ProcessEngineLookupImpl
import nl.info.zac.log.ZacLogger
import nl.info.zac.util.NoArgConstructor
import org.flowable.cmmn.api.runtime.PlanItemInstance
import org.flowable.engine.delegate.TaskListener
import org.flowable.task.api.TaskInfo
import org.flowable.task.service.delegate.BaseTaskListener
import org.flowable.task.service.delegate.DelegateTask

/**
 * Custom Flowable task listener for the AanvullendeInformatie task.
 *
 * This class is used in our [CMMN model](../../../../resources/cmmn/Generiek_zaakafhandelmodel.cmmn.xml)
 * so be careful renaming or moving it to another package because that will break all zaken and tasks
 * that were created with previous versions of our CMMN model.
 */
@NoArgConstructor
class AanvullendeInformatieTaskListener : TaskListener {
    companion object {
        private val LOG = ZacLogger.getLogger(AanvullendeInformatieTaskListener::class)

        private const val STATUS_TOELICHTING = "Status gewijzigd"
        private const val TASK_AANVULLENDE_INFORMATIE_ID = "AANVULLENDE_INFORMATIE"
    }

    override fun notify(delegateTask: DelegateTask) {
        LOG.fine (
            AanvullendeInformatieTaskEventReceived(
                taakId = delegateTask.id,
                state = delegateTask.state,
                eventName = delegateTask.eventName
            )
        )
        with(delegateTask as TaskInfo) {
            when (delegateTask.eventName) {
                BaseTaskListener.EVENTNAME_CREATE -> createdEvent(subScopeId)
                BaseTaskListener.EVENTNAME_COMPLETE -> completedEvent(scopeId, subScopeId)
            }
        }
    }

    private fun createdEvent(subScopeId: String) {
        updateZaakStatusForTask(
            getPlanItemInstance(subScopeId),
            STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE
        )
    }

    private fun completedEvent(scopeId: String, subScopeId: String) {
        if (numberOfAdditionalInfoTasks(scopeId) == 1) {
            updateZaakStatusForTask(
                getPlanItemInstance(subScopeId),
                STATUSTYPE_OMSCHRIJVING_INTAKE
            )
        }
    }

    private fun getPlanItemInstance(subScopeId: String): PlanItemInstance =
        ProcessEngineLookupImpl.getCmmnEngineConfiguration().getCmmnRuntimeService()
            .createPlanItemInstanceQuery()
            .planItemInstanceId(subScopeId)
            .singleResult()

    private fun numberOfAdditionalInfoTasks(scopeId: String) =
        ProcessEngineLookupImpl.getCmmnEngineConfiguration().getCmmnRuntimeService()
            .createPlanItemInstanceQuery()
            .caseInstanceId(scopeId)
            .planItemDefinitionId(TASK_AANVULLENDE_INFORMATIE_ID)
            .planItemInstanceState("active")
            .list().size

    private fun updateZaakStatusForTask(planItemInstance: PlanItemInstance, statustypeOmschrijving: String) =
        getZaak(planItemInstance).let { zaak ->
            getStatustypeDescription(zaak).takeIf { it != statustypeOmschrijving }?.let {
                updateZaakStatus(zaak, statustypeOmschrijving)
            }
        }

    private fun getZaak(planItemInstance: PlanItemInstance): Zaak =
        withFlowableHelper { flowableHelper ->
            flowableHelper.zaakVariabelenService.readZaakUUID(planItemInstance).let { zaakUUID ->
                flowableHelper.zrcClientService.readZaak(zaakUUID)
            }
        }

    private fun getStatustypeDescription(zaak: Zaak): String =
        withFlowableHelper { flowableHelper ->
            flowableHelper.zrcClientService.readStatus(zaak.status).let { zaakStatus ->
                flowableHelper.ztcClientService.readStatustype(zaakStatus.statustype).omschrijving
            }
        }

    private fun updateZaakStatus(zaak: Zaak, statustypeOmschrijving: String) =
        withFlowableHelper { flowableHelper ->
            LOG.info(ZaakStatusChangeStarted(zaakUuid = zaak.uuid, statustypeOmschrijving = statustypeOmschrijving))
            flowableHelper.zgwApiService.createStatusForZaak(
                zaak,
                statustypeOmschrijving,
                STATUS_TOELICHTING
            )
        }

    inline fun <T> withFlowableHelper(block: (FlowableHelper) -> T): T = block(FlowableHelper.getInstance())
}
