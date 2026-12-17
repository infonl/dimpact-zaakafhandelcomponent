/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.bpmn.allowlist

import net.atos.zac.flowable.delegate.ExtendZaakDelegate
import net.atos.zac.flowable.delegate.ResumeZaakDelegate
import net.atos.zac.flowable.delegate.SendEmailDelegate
import net.atos.zac.flowable.delegate.SignDocumentDelegate
import net.atos.zac.flowable.delegate.SuspendZaakDelegate
import net.atos.zac.flowable.delegate.UpdateZaakAssignmentDelegate
import net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate
import nl.info.zac.flowable.bpmn.delegate.SendConfirmationEmailDelegate
import org.flowable.bpmn.converter.BpmnXMLConverter
import org.flowable.bpmn.model.Activity
import org.flowable.bpmn.model.BaseElement
import org.flowable.bpmn.model.EndEvent
import org.flowable.bpmn.model.ExclusiveGateway
import org.flowable.bpmn.model.FlowElement
import org.flowable.bpmn.model.FlowableListener
import org.flowable.bpmn.model.ImplementationType.IMPLEMENTATION_TYPE_CLASS
import org.flowable.bpmn.model.ImplementationType.IMPLEMENTATION_TYPE_EXPRESSION
import org.flowable.bpmn.model.InclusiveGateway
import org.flowable.bpmn.model.ParallelGateway
import org.flowable.bpmn.model.Process
import org.flowable.bpmn.model.SequenceFlow
import org.flowable.bpmn.model.ServiceTask
import org.flowable.bpmn.model.StartEvent
import org.flowable.bpmn.model.TerminateEventDefinition
import org.flowable.bpmn.model.UserTask
import org.flowable.common.engine.impl.util.io.StringStreamSource
import java.nio.charset.StandardCharsets.UTF_8

/**
 * Finds the parts of a BPMN process definition that ZAC does not support, so that an upload cannot run code that
 * ZAC does not provide. ZAC supports plain start events, end events, user tasks, exclusive, inclusive and parallel
 * gateways, sequence flows, service tasks and listeners that run a ZAC delegate, listeners with an expression, and
 * expressions that [BpmnExpressionPolicy] allows. A condition with a language is not supported, because Flowable runs
 * it as a script, without the expression rules of the process engine.
 */
object BpmnModelValidator {
    private val DELEGATE_CLASS_NAMES = setOf(
        ExtendZaakDelegate::class,
        ResumeZaakDelegate::class,
        SendEmailDelegate::class,
        SignDocumentDelegate::class,
        SuspendZaakDelegate::class,
        UpdateZaakAssignmentDelegate::class,
        UpdateZaakJavaDelegate::class,
        SendConfirmationEmailDelegate::class
    ).map { it.java.name }.toSet()

    /**
     * Returns the violations, each prefixed with the id of its element.
     */
    fun findViolations(processDefinitionContent: String): List<String> =
        BpmnXMLConverter()
            .convertToBpmnModel(StringStreamSource(processDefinitionContent, UTF_8), false, true)
            .processes
            .flatMap(::findViolationsOfProcess) +
            BpmnExpressionValidator.findViolationsInXml(processDefinitionContent)

    private fun findViolationsOfProcess(process: Process): List<String> =
        process.eventListeners.map { violation(process, "event listener '${it.implementation}' is not allowed") } +
            process.executionListeners.mapNotNull { findViolationOfListener(process, it) } +
            process.flowElements.flatMap(::findViolationsOfFlowElement)

    private fun findViolationsOfFlowElement(flowElement: FlowElement): List<String> =
        listOfNotNull(findViolationOfFlowElementType(flowElement)?.let { violation(flowElement, it) }) +
            flowElement.executionListeners.mapNotNull { findViolationOfListener(flowElement, it) } +
            (flowElement as? UserTask)?.taskListeners?.mapNotNull { findViolationOfListener(flowElement, it) }.orEmpty() +
            findViolationsOfMultiInstance(flowElement).map { violation(flowElement, it) }

    private fun findViolationOfFlowElementType(flowElement: FlowElement): String? =
        when (flowElement) {
            is StartEvent -> flowElement.eventDefinitions.firstOrNull()?.let {
                "start event with ${it.typeName()} is not allowed"
            }
            is EndEvent -> flowElement.eventDefinitions.firstOrNull { it !is TerminateEventDefinition }?.let {
                "end event with ${it.typeName()} is not allowed"
            }
            is ServiceTask -> findViolationOfServiceTask(flowElement)
            is SequenceFlow -> flowElement.conditionLanguage?.takeIf { it.isNotBlank() }?.let {
                "condition with language '$it' is not allowed"
            }
            is UserTask, is ExclusiveGateway, is InclusiveGateway, is ParallelGateway -> null
            else -> "element ${flowElement.typeName()} is not allowed"
        }

    private fun findViolationOfServiceTask(serviceTask: ServiceTask): String? =
        when {
            !serviceTask.type.isNullOrBlank() -> "service task of type '${serviceTask.type}' is not allowed"
            serviceTask::class != ServiceTask::class -> "element ${serviceTask.typeName()} is not allowed"
            serviceTask.implementationType != IMPLEMENTATION_TYPE_CLASS ->
                "service task with implementation type '${serviceTask.implementationType}' is not allowed"
            serviceTask.implementation !in DELEGATE_CLASS_NAMES ->
                "service task class '${serviceTask.implementation}' is not a ZAC delegate"
            else -> null
        }

    /**
     * Flowable creates the collection handler and the variable aggregations of a multi-instance activity itself,
     * from a class or a delegate expression, so a multi-instance activity may only use a collection expression.
     */
    private fun findViolationsOfMultiInstance(flowElement: FlowElement): List<String> {
        val multiInstanceLoopCharacteristics = (flowElement as? Activity)?.loopCharacteristics ?: return emptyList()
        return listOfNotNull(
            multiInstanceLoopCharacteristics.handler?.implementation?.let {
                "multi-instance collection handler '$it' is not allowed"
            }
        ) + multiInstanceLoopCharacteristics.aggregations?.aggregations.orEmpty().mapNotNull { aggregation ->
            aggregation.implementation?.let { "multi-instance variable aggregation '$it' is not allowed" }
        }
    }

    private fun findViolationOfListener(baseElement: BaseElement, flowableListener: FlowableListener): String? =
        when {
            flowableListener.customPropertiesResolverImplementation != null ->
                "listener custom properties resolver '${flowableListener.customPropertiesResolverImplementation}' " +
                    "is not allowed"
            flowableListener.implementationType == IMPLEMENTATION_TYPE_EXPRESSION -> null
            flowableListener.implementationType == IMPLEMENTATION_TYPE_CLASS &&
                flowableListener.implementation in DELEGATE_CLASS_NAMES -> null
            flowableListener.implementationType == IMPLEMENTATION_TYPE_CLASS ->
                "listener class '${flowableListener.implementation}' is not a ZAC delegate"
            else -> "listener with implementation type '${flowableListener.implementationType}' is not allowed"
        }?.let { violation(baseElement, it) }

    private fun violation(baseElement: BaseElement, reason: String) = "'${baseElement.id}': $reason"

    private fun Any.typeName() = this::class.simpleName
}
