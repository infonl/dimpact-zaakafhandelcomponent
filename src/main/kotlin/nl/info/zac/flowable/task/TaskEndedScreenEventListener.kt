/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.task

import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.flowable.log.EndedTaskZaakNotFound
import nl.info.zac.flowable.util.afterFlowableCommit
import nl.info.zac.log.ZacLogger
import nl.info.zac.screenevent.event.ScreenEventType
import org.flowable.common.engine.api.FlowableException
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType
import org.flowable.common.engine.api.delegate.event.FlowableEntityEvent
import org.flowable.common.engine.api.delegate.event.FlowableEvent
import org.flowable.common.engine.api.delegate.event.FlowableEventListener
import org.flowable.common.engine.impl.context.Context
import org.flowable.task.service.impl.persistence.entity.TaskEntity
import java.util.UUID

/**
 * Listens to the engine instead of the REST calls, because a task also ends without a REST call about it: when its
 * zaak is terminated or closed, or its process ends or is deleted.
 */
class TaskEndedScreenEventListener : FlowableEventListener {
    companion object {
        private val LOG = ZacLogger.getLogger(TaskEndedScreenEventListener::class)
        private const val ANNOUNCED_TASK_IDS_ATTRIBUTE = "zac.announcedEndedTaskIds"
        private val TASK_END_EVENT_TYPES = setOf(FlowableEngineEventType.TASK_COMPLETED, FlowableEngineEventType.ENTITY_DELETED)
    }

    override fun onEvent(event: FlowableEvent) {
        val task = (event as? FlowableEntityEvent)?.entity as? TaskEntity
        if (event.type !in TASK_END_EVENT_TYPES || task == null || !isFirstAnnouncement(task.id)) return
        val zaakUUID = readZaakUUID(task)
        val taskEvent = ScreenEventType.TAAK.updated(task)
        val zaakTakenEvent = zaakUUID?.let { ScreenEventType.ZAAK_TAKEN.updated(it) }
        afterFlowableCommit {
            with(FlowableHelper.getInstance().eventingService) {
                send(taskEvent)
                zaakTakenEvent?.let(::send)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun isFirstAnnouncement(taskId: String): Boolean {
        val commandContext = Context.getCommandContext() ?: return true
        val announcedTaskIds = commandContext.getAttribute(ANNOUNCED_TASK_IDS_ATTRIBUTE) as MutableSet<String>?
            ?: mutableSetOf<String>().also { commandContext.addAttribute(ANNOUNCED_TASK_IDS_ATTRIBUTE, it) }
        return announcedTaskIds.add(taskId)
    }

    /**
     * Reads the zaak through the case or process of the task, which can already be gone when the task ends with it.
     */
    private fun readZaakUUID(task: TaskEntity): UUID? =
        try {
            (task.getVariable(VAR_ZAAK_UUID) as? UUID).also {
                if (it == null) LOG.fine(EndedTaskZaakNotFound(taakId = task.id))
            }
        } catch (flowableException: FlowableException) {
            LOG.fine(EndedTaskZaakNotFound(taakId = task.id), flowableException)
            null
        }

    override fun isFailOnException() = false

    override fun isFireOnTransactionLifecycleEvent() = false

    override fun getOnTransaction(): String? = null
}
