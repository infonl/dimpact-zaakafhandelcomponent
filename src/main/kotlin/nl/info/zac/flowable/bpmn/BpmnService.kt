/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024 Dimpact, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.bpmn

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.transaction.Transactional
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.model.ProcessEngine.BPMN
import nl.info.zac.flowable.ZaakVariabelenService
import nl.info.zac.flowable.bpmn.allowlist.BpmnModelValidator
import nl.info.zac.flowable.bpmn.exception.BpmnProcessDefinitionIdMissingException
import nl.info.zac.flowable.bpmn.exception.BpmnProcessDefinitionMultipleProcessesException
import nl.info.zac.flowable.bpmn.exception.BpmnProcessDefinitionNameMissingException
import nl.info.zac.flowable.bpmn.exception.BpmnProcessDefinitionNotAllowedException
import nl.info.zac.flowable.bpmn.exception.BpmnProcessDefinitionNotFoundException
import nl.info.zac.flowable.bpmn.model.BpmnProcessDefinitionMetadata
import nl.info.zac.flowable.log.UnparseableModificationDate
import nl.info.zac.flowable.log.ZaakProcessStartRequested
import nl.info.zac.log.ZacLogger
import nl.info.zac.time.ZacTime
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.flowable.bpmn.constants.BpmnXMLConstants.BPMN2_NAMESPACE
import org.flowable.bpmn.constants.BpmnXMLConstants.ELEMENT_PROCESS
import org.flowable.bpmn.converter.BpmnXMLConverter
import org.flowable.bpmn.model.ExtensionElement
import org.flowable.bpmn.model.UserTask
import org.flowable.common.engine.impl.util.io.StringStreamSource
import org.flowable.engine.HistoryService
import org.flowable.engine.ProcessEngine
import org.flowable.engine.RepositoryService
import org.flowable.engine.RuntimeService
import org.flowable.engine.repository.Deployment
import org.flowable.engine.repository.ProcessDefinition
import org.flowable.engine.runtime.ProcessInstance
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.StringReader
import java.nio.charset.StandardCharsets.UTF_8
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.imageio.ImageIO
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants

@ApplicationScoped
@Transactional
@NoArgConstructor
@AllOpen
@Suppress("TooManyFunctions")
class BpmnService @Inject constructor(
    private val repositoryService: RepositoryService,
    private val runtimeService: RuntimeService,
    private val historyService: HistoryService,
    private val processEngine: ProcessEngine,
    private val zaaktypeConfigurationService: ZaaktypeConfigurationService,
    private val bpmnProcessDefinitionTaskFormService: BpmnProcessDefinitionTaskFormService
) {
    companion object {
        private val LOG = ZacLogger.getLogger(BpmnService::class)
        private const val DIAGRAM_PADDING = 10
        private const val BACKGROUND_COLOR_THRESHOLD = 240
    }

    /**
     * Returns the BPMN diagram for the process instance of the given zaak UUID as an InputStream
     * or 'null' if no process instance for the given zaak UUID could be found.
     */
    fun getProcessDiagram(zaakUUID: UUID): InputStream? =
        findProcessInstance(zaakUUID)?.let { processInstance ->
            val processDefinition = repositoryService.getProcessDefinition(processInstance.processDefinitionId)
            val bpmnModel = repositoryService.getBpmnModel(processDefinition.id)
            val processEngineConfiguration = processEngine.processEngineConfiguration
            return processEngineConfiguration.getProcessDiagramGenerator()
                .generateDiagram(
                    bpmnModel,
                    "png",
                    runtimeService.getActiveActivityIds(processInstance.id),
                    mutableListOf<String>(),
                    processEngineConfiguration.getActivityFontName(),
                    processEngineConfiguration.getLabelFontName(),
                    processEngineConfiguration.getAnnotationFontName(),
                    processEngineConfiguration.getClassLoader(),
                    1.0,
                    processEngineConfiguration.isDrawSequenceFlowNameWithNoLabelDI
                )
                .let { trimWhitespace(it) }
        }

    private fun trimWhitespace(inputStream: InputStream): InputStream {
        inputStream.use {
            val image = ImageIO.read(inputStream)
            val width = image.width
            val height = image.height

            val top = findTopEdge(image, width, height)
            val bottom = findBottomEdge(image, width, height, top)
            val left = findLeftEdge(image, width, top, bottom)
            val right = findRightEdge(image, width, top, bottom, left)

            val paddedLeft = maxOf(0, left - DIAGRAM_PADDING)
            val paddedTop = maxOf(0, top - DIAGRAM_PADDING)
            val paddedRight = minOf(width - 1, right + DIAGRAM_PADDING)
            val paddedBottom = minOf(height - 1, bottom + DIAGRAM_PADDING)

            val cropped = image.getSubimage(
                paddedLeft,
                paddedTop,
                paddedRight - paddedLeft + 1,
                paddedBottom - paddedTop + 1
            )
            return ByteArrayInputStream(
                ByteArrayOutputStream().also { outputStream ->
                    ImageIO.write(cropped, "png", outputStream)
                }.toByteArray()
            )
        }
    }

    private fun findTopEdge(image: BufferedImage, width: Int, height: Int): Int {
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (!isBackground(image, x, y)) return y
            }
        }
        return 0
    }

    private fun findBottomEdge(image: BufferedImage, width: Int, height: Int, top: Int): Int {
        for (y in height - 1 downTo top) {
            for (x in 0 until width) {
                if (!isBackground(image, x, y)) return y
            }
        }
        return height - 1
    }

    private fun findLeftEdge(image: BufferedImage, width: Int, top: Int, bottom: Int): Int {
        for (x in 0 until width) {
            for (y in top..bottom) {
                if (!isBackground(image, x, y)) return x
            }
        }
        return 0
    }

    private fun findRightEdge(image: BufferedImage, width: Int, top: Int, bottom: Int, left: Int): Int {
        for (x in width - 1 downTo left) {
            for (y in top..bottom) {
                if (!isBackground(image, x, y)) return x
            }
        }
        return width - 1
    }

    private fun isBackground(image: BufferedImage, x: Int, y: Int): Boolean {
        val color = Color(image.getRGB(x, y), true)
        return color.alpha == 0 ||
            (
                color.red > BACKGROUND_COLOR_THRESHOLD &&
                    color.green > BACKGROUND_COLOR_THRESHOLD &&
                    color.blue > BACKGROUND_COLOR_THRESHOLD
                )
    }

    fun isZaakProcessDriven(zaakUUID: UUID): Boolean = findProcessInstance(zaakUUID) != null

    fun findProcessDefinitionByZaak(zaakUUID: UUID): ProcessDefinition? =
        findProcessInstance(zaakUUID)?.let { processInstance ->
            repositoryService.getProcessDefinition(processInstance.processDefinitionId)
        }

    fun findProcessDefinitionByProcessDefinitionKey(processDefinitionKey: String): ProcessDefinition? =
        repositoryService.createProcessDefinitionQuery()
            .processDefinitionKey(processDefinitionKey)
            .active()
            .latestVersion()
            .singleResult()

    fun readProcessDefinitionByProcessDefinitionKey(processDefinitionKey: String): ProcessDefinition =
        findProcessDefinitionByProcessDefinitionKey(processDefinitionKey)
            ?: throw BpmnProcessDefinitionNotFoundException(
                "No BPMN process definition found for process definition key: '$processDefinitionKey'"
            )

    fun startProcess(
        zaak: Zaak,
        zaaktype: ZaakType,
        processDefinitionKey: String,
        zaakData: Map<String, Any>? = null
    ) {
        val zaaktypeUUID = zaaktype.url.extractUuid()
        LOG.info(ZaakProcessStartRequested(zaakUuid = zaak.uuid, processDefinitionKey = processDefinitionKey))
        val processInstanceBuilder = runtimeService.createProcessInstanceBuilder()
            .processDefinitionKey(processDefinitionKey)
            .businessKey(zaak.uuid.toString())
            .variable(ZaakVariabelenService.VAR_ZAAK_UUID, zaak.uuid)
            .variable(ZaakVariabelenService.VAR_ZAAK_IDENTIFICATIE, zaak.identificatie)
            .variable(ZaakVariabelenService.VAR_ZAAKTYPE_UUID, zaaktypeUUID)
            .variable(ZaakVariabelenService.VAR_ZAAKTYPE_OMSCHRIJVING, zaaktype.omschrijving)
        zaakData?.let(processInstanceBuilder::variables)
        processInstanceBuilder.start()
    }

    fun listProcessDefinitions(): List<ProcessDefinition> =
        repositoryService.createProcessDefinitionQuery()
            .latestVersion()
            .orderByProcessDefinitionName().asc()
            .list()

    fun readProcessDefinitionModel(processDefinitionId: String): InputStream =
        repositoryService.getProcessModel(processDefinitionId)

    fun addProcessDefinition(filename: String, processDefinitionContent: String): Deployment {
        assertSingleProcessWithIdAndName(processDefinitionContent)
        assertOnlySupportedParts(processDefinitionContent)
        return repositoryService.createDeployment()
            .addString(filename, processDefinitionContent)
            .name(filename)
            .enableDuplicateFiltering()
            .deploy()
    }

    private fun assertSingleProcessWithIdAndName(processDefinitionContent: String) {
        val processes = BpmnXMLConverter()
            .convertToBpmnModel(StringStreamSource(processDefinitionContent, UTF_8), false, true)
            .processes
        assertAtMostOneProcess(processDefinitionContent)
        val process = processes.firstOrNull()
            ?: throw BpmnProcessDefinitionIdMissingException("BPMN process definition has no id")
        if (process.isExecutable && process.name.isNullOrBlank()) {
            throw BpmnProcessDefinitionNameMissingException("BPMN process definition with key '${process.id}' has no name")
        }
    }

    private fun assertOnlySupportedParts(processDefinitionContent: String) {
        BpmnModelValidator.findViolations(processDefinitionContent)
            .takeIf { it.isNotEmpty() }
            ?.let { throw BpmnProcessDefinitionNotAllowedException(it) }
    }

    private fun assertAtMostOneProcess(processDefinitionContent: String) {
        if (countProcessElements(processDefinitionContent) > 1) {
            throw BpmnProcessDefinitionMultipleProcessesException(
                "BPMN process definition contains more than one process"
            )
        }
    }

    /**
     * Counts the `<process>` elements in the XML itself, because Flowable's BpmnXMLConverter does not create a
     * process for a `<process>` without an id: it adds the elements of that process to the process before it.
     */
    private fun countProcessElements(processDefinitionContent: String): Int {
        val xmlStreamReader = XMLInputFactory.newInstance().apply {
            setProperty(XMLInputFactory.SUPPORT_DTD, false)
            setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
        }.createXMLStreamReader(StringReader(processDefinitionContent))
        try {
            var processElementCount = 0
            while (xmlStreamReader.hasNext()) {
                if (xmlStreamReader.next() == XMLStreamConstants.START_ELEMENT &&
                    xmlStreamReader.localName == ELEMENT_PROCESS &&
                    xmlStreamReader.namespaceURI == BPMN2_NAMESPACE
                ) {
                    processElementCount++
                }
            }
            return processElementCount
        } finally {
            xmlStreamReader.close()
        }
    }

    fun deleteProcessDefinition(processDefinitionKey: String) {
        repositoryService.createDeploymentQuery()
            .processDefinitionKey(processDefinitionKey)
            .list()
            .forEach { repositoryService.deleteDeployment(it.id, true) }
        bpmnProcessDefinitionTaskFormService.deleteAllFormsForProcessDefinition(processDefinitionKey)
    }

    /**
     * Returns a process instance for the given zaak UUID or null if no process instance is found.
     */
    private fun findProcessInstance(zaakUUID: UUID): ProcessInstance? =
        runtimeService.createProcessInstanceQuery()
            .processInstanceBusinessKey(zaakUUID.toString())
            .singleResult()

    /**
     * Deletes the running process instance of the zaak, together with its open tasks, and keeps its history.
     */
    fun deleteProcessInstance(zaakUUID: UUID, deleteReason: String? = null) {
        findProcessInstance(zaakUUID)?.let { runtimeService.deleteProcessInstance(it.id, deleteReason) }
    }

    /**
     * Deletes the process instance of the zaak and the history of every process instance of the zaak.
     */
    fun deleteProcessInstanceAndHistory(zaakUUID: UUID) {
        deleteProcessInstance(zaakUUID, "Zaak deleted")
        historyService.createHistoricProcessInstanceQuery()
            .processInstanceBusinessKey(zaakUUID.toString())
            .list()
            .forEach { historyService.deleteHistoricProcessInstance(it.id) }
    }

    /**
     * Returns a list of unique BPMN process definition keys used in process instances
     */
    fun findUniqueBpmnProcessDefinitionKeysFromProcessInstances() =
        historyService.createHistoricProcessInstanceQuery()
            .list()
            .map { it.processDefinitionKey }
            .toSet()

    /**
     * Returns a list of unique BPMN process definition keys used in zaaktype BPMN configurations
     */
    fun findUniqueBpmnProcessDefinitionKeysFromConfigurations() =
        zaaktypeConfigurationService.listDefinitionKeysBoundTo(BPMN).toSet()

    /**
     * Returns if a process definition has current or historic process instances
     * linked to it
     *
     * @param processDefinitionKey Process definition key
     */
    fun hasProcessInstances(processDefinitionKey: String) =
        historyService.createHistoricProcessInstanceQuery()
            .processDefinitionKey(processDefinitionKey)
            .count() > 0

    /**
     * Returns if a process definition has zaaktype BPMN configurations linked to it
     *
     * @param processDefinitionKey Process definition key
     */
    fun hasLinkedZaaktypeBpmnConfiguration(processDefinitionKey: String) =
        zaaktypeConfigurationService.listDefinitionKeysBoundTo(BPMN)
            .contains(processDefinitionKey)

    /**
     * Returns if a process definition is in use
     *
     * @param processDefinitionKey Process definition key
     */
    fun isProcessDefinitionInUse(processDefinitionKey: String) =
        hasProcessInstances(processDefinitionKey) || hasLinkedZaaktypeBpmnConfiguration(processDefinitionKey)

    fun getProcessDefinitionMetadata(processDefinition: ProcessDefinition): BpmnProcessDefinitionMetadata {
        var documentation: String? = null
        var modificationDate: ZonedDateTime? = null
        val formKeys: MutableList<String> = mutableListOf()
        val bpmnModel = repositoryService.getBpmnModel(processDefinition.id)

        // Fill metadata based on the first process
        bpmnModel.processes.firstOrNull()?.let { first ->
            documentation = first.documentation
            modificationDate = getModificationDate(processDefinition.key, first.extensionElements)
        }
        // Find all user tasks with form keys
        bpmnModel.processes.forEach { process ->
            process.flowElements
                .filterIsInstance<UserTask>()
                .forEach { userTask ->
                    userTask.formKey?.let { formKey ->
                        formKeys.add(formKey)
                    }
                }
        }
        return BpmnProcessDefinitionMetadata(
            documentation = documentation,
            modificationDate = modificationDate,
            uploadDate = getUploadDate(processDefinition.deploymentId),
            formKeys = formKeys,
        )
    }

    private fun getModificationDate(
        processDefinitionKey: String,
        extensionElements: Map<String, List<ExtensionElement>>
    ): ZonedDateTime? {
        return extensionElements["modificationdate"]
            ?.firstOrNull()
            ?.elementText
            ?.let { modificationDate ->
                try {
                    ZonedDateTime.parse(modificationDate)
                } catch (dateTimeParseException: DateTimeParseException) {
                    LOG.warning(
                        UnparseableModificationDate(processDefinitionKey = processDefinitionKey, modificationDate = modificationDate),
                        dateTimeParseException
                    )
                    null
                }
            }
    }

    private fun getUploadDate(deploymentId: String): ZonedDateTime? {
        return repositoryService.createDeploymentQuery()
            .deploymentId(deploymentId)
            .singleResult()
            ?.deploymentTime
            ?.let { ZonedDateTime.ofInstant(it.toInstant(), ZacTime.ZONE) }
    }
}
