/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.task

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.servlet.http.HttpSession
import jakarta.validation.Valid
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.PATCH
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import kotlinx.coroutines.CoroutineDispatcher
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.generated.SoortEnum
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.zac.app.informatieobjecten.converter.RestInformatieobjectConverter
import nl.info.zac.app.informatieobjecten.model.RestFileUpload
import nl.info.zac.app.log.DocumentAlreadySignedForTask
import nl.info.zac.app.task.converter.RestTaskConverter
import nl.info.zac.app.task.converter.RestTaskHistoryConverter
import nl.info.zac.app.task.model.RestTask
import nl.info.zac.app.task.model.RestTaskAssignData
import nl.info.zac.app.task.model.RestTaskDistributeData
import nl.info.zac.app.task.model.RestTaskDocumentData
import nl.info.zac.app.task.model.RestTaskHistoryLine
import nl.info.zac.app.task.model.RestTaskReleaseData
import nl.info.zac.app.task.model.toTaskDistribution
import nl.info.zac.authentication.ActiveSession
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.launchAsLoggedInUser
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.configuration.FileSizeConfiguration
import nl.info.zac.enkelvoudiginformatieobject.EnkelvoudigInformatieObjectUpdateService
import nl.info.zac.event.EventingService
import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.flowable.ZaakVariabelenService
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.flowable.task.TaakVariabelenService
import nl.info.zac.flowable.task.TaakVariabelenService.Companion.TAAK_DATA_DOCUMENTEN_VERZENDEN_POST
import nl.info.zac.flowable.task.TaakVariabelenService.Companion.TAAK_DATA_MULTIPLE_VALUE_JOIN_CHARACTER
import nl.info.zac.flowable.task.TaakVariabelenService.Companion.TAAK_DATA_TOELICHTING
import nl.info.zac.flowable.task.TaakVariabelenService.Companion.TAAK_DATA_VERZENDDATUM
import nl.info.zac.flowable.task.isZaakHervatten
import nl.info.zac.flowable.task.readSignatures
import nl.info.zac.flowable.task.readZaakUUID
import nl.info.zac.flowable.util.isOpen
import nl.info.zac.log.ZacLogger
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.assertPolicy
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.search.IndexingService
import nl.info.zac.shared.helper.SuspensionZaakHelper
import nl.info.zac.signalering.SignaleringService
import nl.info.zac.signalering.event.signaleringEvent
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.signalering.model.SignaleringZoekParameters
import nl.info.zac.task.BpmnTaskFormRuntimeService
import nl.info.zac.task.TaskService
import nl.info.zac.time.toDate
import nl.info.zac.time.toLocalDate
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.readZaakAutorisatieGegevens
import org.flowable.task.api.Task
import org.flowable.task.api.TaskInfo
import org.jboss.resteasy.annotations.providers.multipart.MultipartForm
import java.time.LocalDate
import java.util.UUID

private const val REDEN_ZAAK_HERVATTEN = "Aanvullende informatie geleverd"
private const val REDEN_TAAK_AFGESLOTEN = "Afgesloten"

@Singleton
@Path("taken")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@NoArgConstructor
@AllOpen
@Suppress("TooManyFunctions", "LongParameterList")
class TaskRestService @Inject constructor(
    private val taskService: TaskService,
    private val flowableTaskService: FlowableTaskService,
    private val taakVariabelenService: TaakVariabelenService,
    private val indexingService: IndexingService,
    private val restTaskConverter: RestTaskConverter,
    private val eventingService: EventingService,
    private val loggedInUserInstance: Instance<LoggedInUser>,
    @ActiveSession
    private val httpSession: Instance<HttpSession>,
    private val restInformatieobjectConverter: RestInformatieobjectConverter,
    private val zgwApiService: ZgwApiService,
    private val zrcClientService: ZrcClientService,
    private val drcClientService: DrcClientService,
    private val signaleringService: SignaleringService,
    private val taakHistorieConverter: RestTaskHistoryConverter,
    private val policyService: PolicyService,
    private val enkelvoudigInformatieObjectUpdateService: EnkelvoudigInformatieObjectUpdateService,
    private val suspensionZaakHelper: SuspensionZaakHelper,
    private val bpmnTaskFormRuntimeService: BpmnTaskFormRuntimeService,
    private val zaakVariabelenService: ZaakVariabelenService,
    private val fileSizeConfiguration: FileSizeConfiguration,
    private val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,

    /**
     * Declare a Kotlin coroutine dispatcher here so that it can be overridden in unit tests with a test dispatcher
     * while in normal operation it will be injected using [nl.info.zac.util.CoroutineDispatcherProducer].
     */
    private val dispatcher: CoroutineDispatcher
) {
    companion object {
        private val LOG = ZacLogger.getLogger(TaskRestService::class)
    }

    @GET
    @Path("zaak/{zaakUUID}")
    fun listTasksForZaak(@PathParam("zaakUUID") zaakUUID: UUID): List<RestTask> {
        val loggedInUser = loggedInUserInstance.get()
        val zaak = zrcClientService.readZaak(zaakUUID)
        val zaakAutorisatieGegevens = zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(zrcClientService, zaak)
        assertPolicy(
            policyService.readZaakRechten(
                zaak = zaak,
                loggedInUser = loggedInUser,
                zaakAutorisatieGegevens = zaakAutorisatieGegevens
            ).canLezen
        )
        return restTaskConverter.toRestTasks(taskService.listTasksForZaak(zaakUUID), zaakAutorisatieGegevens)
    }

    @GET
    @Path("{taskId}")
    fun readTask(@PathParam("taskId") taskId: String): RestTask {
        flowableTaskService.readTask(taskId).let { task ->
            assertPolicy(policyService.readTaakRechten(task).canLezen)
            deleteSignaleringen(task)
            val restTask = restTaskConverter.toRestTask(task)
            if (task.isOpen()) {
                restTask.formioFormulier?.let {
                    restTask.formioFormulier = bpmnTaskFormRuntimeService.renderFormioFormulier(restTask)
                    addZaakdata(restTask)
                }
            }
            return restTask
        }
    }

    @PUT
    @Path("taakdata")
    fun updateTaskData(restTask: RestTask): RestTask {
        readOpenTask(restTask).let {
            assertPolicy(it.isOpen() && policyService.readTaakRechten(it).canWijzigen)
            taakVariabelenService.setTaskData(it, restTask.taakdata)
            taakVariabelenService.setTaskInformation(it, restTask.taakinformatie)
            val updatedTask = updateDescriptionAndDueDate(restTask)
            eventingService.send(ScreenEventType.TAAK.updated(updatedTask))
            eventingService.send(ScreenEventType.ZAAK_TAKEN.updated(restTask.zaakUuid))
            indexingService.addOrUpdateTaak(updatedTask.id)
            // The frontend reloads the werklijst right away,
            // but Solr's auto soft commit makes the change searchable only after 3 seconds
            indexingService.softCommit()
            return restTask
        }
    }

    private fun updateDescriptionAndDueDate(restTask: RestTask): Task {
        readOpenTask(restTask).let { task ->
            restTask.toelichting?.let { task.description = it }
            restTask.fataledatum?.let { task.dueDate = it.toDate() }
            return flowableTaskService.updateTask(task)
        }
    }

    @PUT
    @Path("lijst/verdelen")
    fun assignTasksFromList(@Valid restTaskDistributeData: RestTaskDistributeData) {
        // Only the 'zaken taken verdelen' permission is currently required to assign tasks from the list.
        // Checking the user's authorization for each task's zaaktype could improve this in the future.
        assertPolicy(policyService.readWerklijstRechten().canZakenTakenVerdelen)
        // this can be a long-running operation so run it asynchronously
        dispatcher.launchAsLoggedInUser(loggedInUserInstance) { loggedInUser ->
            taskService.assignTasks(
                taskDistribution = restTaskDistributeData.toTaskDistribution(),
                loggedInUser = loggedInUser,
                screenEventResourceId = restTaskDistributeData.screenEventResourceId
            )
        }
    }

    @PUT
    @Path("lijst/vrijgeven")
    fun releaseTaskFromList(@Valid restTaskReleaseData: RestTaskReleaseData) {
        assertPolicy(policyService.readWerklijstRechten().canZakenTakenVerdelen)
        // this can be a long-running operation so run it asynchronously
        dispatcher.launchAsLoggedInUser(loggedInUserInstance) { loggedInUser ->
            taskService.releaseTasks(
                taskIds = restTaskReleaseData.taken.map { it.taakId },
                reason = restTaskReleaseData.reden,
                loggedInUser = loggedInUser,
                screenEventResourceId = restTaskReleaseData.screenEventResourceId
            )
        }
    }

    @PATCH
    @Path("lijst/toekennen/mij")
    fun assignTaskToLoggedInUserFromList(
        restTaskAssignData: RestTaskAssignData
    ): RestTask {
        // Checking the user's authorization for the task's zaaktype could improve this in the future.
        assertPolicy(policyService.readWerklijstRechten().canZakenTaken)
        val task = assignLoggedInUserToTask(restTaskAssignData)
        return restTaskConverter.toRestTask(task)
    }

    @PATCH
    @Path("toekennen")
    fun assignTask(restTaskAssignData: RestTaskAssignData) {
        val task = flowableTaskService.readOpenTask(restTaskAssignData.taakId)
        assertPolicy(task.isOpen() && policyService.readTaakRechten(task).canToekennen)
        taskService.assignTask(
            task = task,
            groupId = restTaskAssignData.groepId,
            username = restTaskAssignData.behandelaarId,
            reason = restTaskAssignData.reden,
            loggedInUser = loggedInUserInstance.get()
        )
    }

    @PATCH
    @Path("toekennen/mij")
    fun assignTaskToLoggedInUser(restTaskAssignData: RestTaskAssignData) =
        assignLoggedInUserToTask(restTaskAssignData).let { restTaskConverter.toRestTask(it) }

    @PATCH
    @Path("complete")
    fun completeTask(restTask: RestTask): RestTask {
        val openTask = readOpenTask(restTask)
        assertPolicy(openTask.isOpen() && policyService.readTaakRechten(openTask).canWijzigen)

        val loggedInUsername = loggedInUserInstance.get().username
        // Assigning bumps the task revision, so continue with the task as returned by the assignment.
        // Using the stale instance would fail with an optimistic locking exception further down.
        val task = if (restTask.behandelaar?.username != loggedInUsername) {
            flowableTaskService.assignTaskToUser(openTask.id, loggedInUsername, REDEN_TAAK_AFGESLOTEN)
        } else {
            openTask
        }

        val zaak = zrcClientService.readZaak(restTask.zaakUuid)
        val updatedTask = restTask.formioFormulier?.let {
            bpmnTaskFormRuntimeService.submit(restTask, task, zaak)
        } ?: processHardCodedFormTask(restTask, zaak)

        return flowableTaskService.completeTask(updatedTask).also {
            eventingService.send(ScreenEventType.TAAK.updated(it))
            eventingService.send(ScreenEventType.ZAAK_TAKEN.updated(restTask.zaakUuid))
            eventingService.send(signaleringEvent(SignaleringType.Type.TAAK_AFGEROND, it, loggedInUserInstance.get()))
            indexingService.addOrUpdateZaakOrThrow(restTask.zaakUuid, false)
            // Also makes the removal of the completed task from the index searchable before the werklijst reloads
            indexingService.softCommit()
        }.let { restTaskConverter.toRestTask(it) }
    }

    private fun addZaakdata(restTask: RestTask) = restTask.taakdata?.apply {
        putAll(readFilteredZaakdata(restTask))
    } ?: {
        restTask.taakdata = readFilteredZaakdata(restTask).toMutableMap()
    }

    private fun readFilteredZaakdata(restTask: RestTask) =
        zaakVariabelenService.readProcessZaakdata(restTask.zaakUuid)
            .filterNot {
                it.key.equals(ZaakVariabelenService.VAR_ZAAK_UUID) ||
                    it.key.equals(
                        ZaakVariabelenService.VAR_ZAAKTYPE_UUID
                    )
            }

    private fun processHardCodedFormTask(restTask: RestTask, zaak: Zaak): Task {
        val updatedTask = updateDescriptionAndDueDate(restTask)
        createDocuments(restTask, zaak)
        if (restTask.taakdata?.let(::isZaakHervatten) == true) {
            suspensionZaakHelper.resumeZaak(zaak, REDEN_ZAAK_HERVATTEN)
        }
        restTask.taakdata?.let { taakdata ->
            taakdata[TAAK_DATA_DOCUMENTEN_VERZENDEN_POST]?.let {
                updateVerzenddatumEnkelvoudigInformatieObjecten(
                    documenten = it.toString(),
                    // implicitly assume that the verzenddatum key is present in taakdata
                    verzenddatumString = taakdata.getValue(TAAK_DATA_VERZENDDATUM).toString(),
                    toelichting = taakdata[TAAK_DATA_TOELICHTING]?.toString()
                )
            }
            signEnkelvoudigInformatieobjecten(taakdata, zaak)
        }
        taakVariabelenService.setTaskData(updatedTask, restTask.taakdata)
        taakVariabelenService.setTaskInformation(updatedTask, restTask.taakinformatie)
        return updatedTask
    }

    @POST
    @Path("upload/{uuid}/{field}")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    fun uploadFile(
        @PathParam("field") field: String,
        @PathParam("uuid") uuid: UUID,
        @Valid @MultipartForm data: RestFileUpload
    ): Response {
        val file = data.file?.takeIf { it.isNotEmpty() } ?: throw InputValidationFailedException(
            errorCode = ErrorCode.ERROR_CODE_DOCUMENT_UPLOAD_INVALID,
            message = "An empty document cannot be uploaded"
        )
        // a task form attachment is kept in the HTTP session until the form is submitted, so it is
        // bound by the in-memory limit rather than by the much larger maximum document size
        fileSizeConfiguration.assertFileCanBeHeldInMemory(file.size.toLong())
        httpSession.get().setAttribute("_FILE__${uuid}__$field", data)
        return Response.ok("\"Success\"").build()
    }

    @GET
    @Path("{taskId}/historie")
    fun listHistory(@PathParam("taskId") taskId: String): List<RestTaskHistoryLine> {
        assertPolicy(policyService.readTaakRechten(flowableTaskService.readTask(taskId)).canLezen)
        return flowableTaskService.listHistorieForTask(taskId).let(taakHistorieConverter::convert)
    }

    private fun assignLoggedInUserToTask(restTaskAssignData: RestTaskAssignData): Task {
        val task = flowableTaskService.readOpenTask(restTaskAssignData.taakId)
        assertPolicy(task.isOpen() && policyService.readTaakRechten(task).canToekennen)
        val loggedInUser = loggedInUserInstance.get()
        return taskService.assignTask(
            task = task,
            groupId = restTaskAssignData.groepId,
            username = loggedInUser.username,
            reason = restTaskAssignData.reden,
            loggedInUser = loggedInUser
        )
    }

    @Suppress("NestedBlockDepth")
    private fun createDocuments(restTask: RestTask, zaak: Zaak) {
        val httpSession = httpSession.get()
        restTask.taakdata?.let { taakdata ->
            for (key in taakdata.keys) {
                val fileKey = "_FILE__${restTask.id}__$key"
                httpSession.getAttribute(fileKey)?.let { uploadedFile ->
                    taakdata[key]?.let { jsonDocumentData ->
                        try {
                            val restTaskDocumentData = ObjectMapper().readValue(
                                jsonDocumentData as String,
                                RestTaskDocumentData::class.java
                            )
                            val enkelvoudigInformatieObjectCreateLockRequest = restInformatieobjectConverter.convert(
                                restTaskDocumentData,
                                uploadedFile as RestFileUpload
                            )
                            val zaakInformatieobject = zgwApiService.createZaakInformatieobjectForZaak(
                                zaak = zaak,
                                enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectCreateLockRequest,
                                titel = enkelvoudigInformatieObjectCreateLockRequest.titel,
                                beschrijving = ConfigurationService.OMSCHRIJVING_TAAK_DOCUMENT,
                                omschrijvingVoorwaardenGebruiksrechten = ConfigurationService.OMSCHRIJVING_VOORWAARDEN_GEBRUIKSRECHTEN
                            )
                            taakdata.replace(
                                key,
                                zaakInformatieobject.informatieobject.extractUuid().toString()
                            )
                        } catch (jsonProcessingException: JsonProcessingException) {
                            throw IllegalArgumentException(
                                "Invalid JSON document data received: '$jsonDocumentData'",
                                jsonProcessingException
                            )
                        } finally {
                            httpSession.removeAttribute(fileKey)
                        }
                        // document can be uploaded but removed afterward
                    } ?: httpSession.removeAttribute(fileKey)
                }
            }
        }
    }

    private fun signEnkelvoudigInformatieobjecten(taakdata: Map<String, Any>, zaak: Zaak) {
        readSignatures(taakdata)?.let { signature ->
            signature.split(
                TAAK_DATA_MULTIPLE_VALUE_JOIN_CHARACTER.toRegex()
            ).dropLastWhile { it.isEmpty() }.toTypedArray()
                .filter { it.isNotEmpty() }
                .map(UUID::fromString)
                .map(drcClientService::readEnkelvoudigInformatieobject)
                .forEach { enkelvoudigInformatieobject ->
                    // note: the DRC API can return an empty ondertekening soort when no signature is present,
                    // even when this is not permitted according to the OpenAPI spec
                    if (enkelvoudigInformatieobject.ondertekening?.let { it.soort != SoortEnum.EMPTY } == true) {
                        LOG.warning(
                            DocumentAlreadySignedForTask(informatieobjectIdentificatie = enkelvoudigInformatieobject.identificatie)
                        )
                        throw InputValidationFailedException(ErrorCode.ERROR_CODE_DOCUMENT_HAS_ALREADY_BEEN_SIGNED)
                    }
                    assertPolicy(policyService.readDocumentRechten(enkelvoudigInformatieobject, zaak).canOndertekenen)
                    enkelvoudigInformatieObjectUpdateService.ondertekenEnkelvoudigInformatieObject(
                        enkelvoudigInformatieobject.url.extractUuid()
                    )
                }
        }
    }

    private fun readOpenTask(restTask: RestTask) =
        restTask.id?.let(flowableTaskService::readOpenTask)
            ?: throw InputValidationFailedException(message = "A task id is required")

    private fun deleteSignaleringen(taskInfo: TaskInfo) {
        loggedInUserInstance.get().let { loggedInUser ->
            signaleringService.deleteSignaleringen(
                SignaleringZoekParameters(loggedInUser)
                    .types(SignaleringType.Type.TAAK_OP_NAAM)
                    .subject(taskInfo)
            )
            signaleringService.deleteSignaleringen(
                SignaleringZoekParameters(loggedInUser)
                    .types(SignaleringType.Type.ZAAK_DOCUMENT_TOEGEVOEGD)
                    .subjectZaak(readZaakUUID(taskInfo))
            )
        }
    }

    private fun updateVerzenddatumEnkelvoudigInformatieObjecten(
        documenten: String,
        verzenddatumString: String,
        toelichting: String?
    ) {
        val verzenddatum = verzenddatumString.toLocalDate()
        documenten.split(
            TAAK_DATA_MULTIPLE_VALUE_JOIN_CHARACTER.toRegex()
        ).dropLastWhile { it.isEmpty() }.toTypedArray()
            .forEach { documentUUID ->
                setVerzenddatumEnkelvoudigInformatieObject(
                    UUID.fromString(documentUUID),
                    verzenddatum,
                    toelichting
                )
            }
    }

    private fun setVerzenddatumEnkelvoudigInformatieObject(
        uuid: UUID,
        verzenddatum: LocalDate,
        toelichting: String?
    ) {
        val informatieobject = drcClientService.readEnkelvoudigInformatieobject(uuid)
        enkelvoudigInformatieObjectUpdateService.verzendEnkelvoudigInformatieObject(
            informatieobject.url.extractUuid(),
            verzenddatum,
            toelichting
        )
    }

}
