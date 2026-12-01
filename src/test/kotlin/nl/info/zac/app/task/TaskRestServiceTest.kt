/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.task

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import jakarta.enterprise.inject.Instance
import jakarta.json.Json
import jakarta.servlet.http.HttpSession
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.drc.model.createOndertekening
import nl.info.client.zgw.drc.model.generated.SoortEnum
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.test.org.flowable.task.api.createTestTask
import nl.info.test.org.flowable.task.service.impl.persistence.entity.createHistoricTaskInstanceEntityImpl
import nl.info.zac.app.informatieobjecten.converter.RestInformatieobjectConverter
import nl.info.zac.app.informatieobjecten.model.RestFileUpload
import nl.info.zac.app.model.createRESTUser
import nl.info.zac.app.task.converter.RestTaskConverter
import nl.info.zac.app.task.converter.RestTaskHistoryConverter
import nl.info.zac.app.task.model.createRestTask
import nl.info.zac.app.task.model.createRestTaskAssignData
import nl.info.zac.app.task.model.createRestTaskDistributeData
import nl.info.zac.app.task.model.createRestTaskDistributeTask
import nl.info.zac.app.task.model.createRestTaskReleaseData
import nl.info.zac.app.task.model.toTaskDistribution
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.configuration.FileSizeConfiguration
import nl.info.zac.enkelvoudiginformatieobject.EnkelvoudigInformatieObjectUpdateService
import nl.info.zac.event.EventingService
import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.flowable.ZaakVariabelenService
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.flowable.task.TaakVariabelenService
import nl.info.zac.flowable.task.TaakVariabelenService.Companion.TAAK_DATA_DOCUMENTEN_VERZENDEN_POST
import nl.info.zac.flowable.task.TaakVariabelenService.Companion.TAAK_DATA_VERZENDDATUM
import nl.info.zac.flowable.task.exception.TaskNotFoundException
import nl.info.zac.identity.model.getFullName
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.exception.PolicyException
import nl.info.zac.policy.output.createDocumentRechtenAllDeny
import nl.info.zac.policy.output.createTaakRechtenAllDeny
import nl.info.zac.policy.output.createWerklijstRechten
import nl.info.zac.policy.output.createWerklijstRechtenAllDeny
import nl.info.zac.policy.output.createZaakRechten
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.search.IndexingService
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.shared.helper.SuspensionZaakHelper
import nl.info.zac.signalering.SignaleringService
import nl.info.zac.signalering.event.SignaleringEvent
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.task.BpmnTaskFormRuntimeService
import nl.info.zac.task.TaskService
import nl.info.zac.time.ZacTime
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import org.flowable.task.api.history.HistoricTaskInstance
import java.net.URI
import java.time.LocalDate
import java.util.UUID
import kotlin.io.reader

@Suppress("LargeClass")
class TaskRestServiceTest : BehaviorSpec({
    val drcClientService = mockk<DrcClientService>()
    val enkelvoudigInformatieObjectUpdateService = mockk<EnkelvoudigInformatieObjectUpdateService>()
    val eventingService = mockk<EventingService>()
    val httpSessionInstance = mockk<Instance<HttpSession>>()
    val indexingService = mockk<IndexingService>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val policyService = mockk<PolicyService>()
    val taakVariabelenService = mockk<TaakVariabelenService>()
    val restTaskConverter = mockk<RestTaskConverter>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val zrcClientService = mockk<ZrcClientService>()
    val suspensionZaakHelper = mockk<SuspensionZaakHelper>()
    val restInformatieobjectConverter = mockk<RestInformatieobjectConverter>()
    val signaleringService = mockk<SignaleringService>()
    val taakHistorieConverter = mockk<RestTaskHistoryConverter>()
    val zgwApiService = mockk<ZgwApiService>()
    val taskService = mockk<TaskService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()
    val bpmnTaskFormRuntimeService = mockk<BpmnTaskFormRuntimeService>()
    val zaakVariabelenService = mockk<ZaakVariabelenService>()
    val testDispatcher = StandardTestDispatcher()
    val taskRestService = TaskRestService(
        drcClientService = drcClientService,
        enkelvoudigInformatieObjectUpdateService = enkelvoudigInformatieObjectUpdateService,
        eventingService = eventingService,
        httpSession = httpSessionInstance,
        indexingService = indexingService,
        loggedInUserInstance = loggedInUserInstance,
        policyService = policyService,
        taakVariabelenService = taakVariabelenService,
        restTaskConverter = restTaskConverter,
        flowableTaskService = flowableTaskService,
        zrcClientService = zrcClientService,
        suspensionZaakHelper = suspensionZaakHelper,
        restInformatieobjectConverter = restInformatieobjectConverter,
        signaleringService = signaleringService,
        taakHistorieConverter = taakHistorieConverter,
        zgwApiService = zgwApiService,
        taskService = taskService,
        bpmnTaskFormRuntimeService = bpmnTaskFormRuntimeService,
        zaakVariabelenService = zaakVariabelenService,
        fileSizeConfiguration = FileSizeConfiguration(maxFileSizeMB = 80L, maxInMemoryFileSizeMB = 80L),
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService,
        dispatcher = testDispatcher
    )
    val loggedInUser = createLoggedInUser()

    afterEach {
        checkUnnecessaryStub()
    }

    context("Assigning a task") {
        given("a task is not yet assigned") {
            val restTaakToekennenGegevens = createRestTaskAssignData()
            val task = createTestTask()
            every { loggedInUserInstance.get() } returns loggedInUser
            every { flowableTaskService.readOpenTask(restTaakToekennenGegevens.taakId) } returns task
            every {
                taskService.assignTask(
                    task = task,
                    groupId = restTaakToekennenGegevens.groepId,
                    username = restTaakToekennenGegevens.behandelaarId,
                    reason = restTaakToekennenGegevens.reden,
                    loggedInUser = loggedInUser
                )
            } returns task

            `when`("the task is assigned with a user who has permission") {
                every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny(toekennen = true)

                taskRestService.assignTask(restTaakToekennenGegevens)

                then(
                    "the task is correctly assigned"
                ) {
                    verify(exactly = 1) {
                        taskService.assignTask(
                            task = task,
                            groupId = restTaakToekennenGegevens.groepId,
                            username = restTaakToekennenGegevens.behandelaarId,
                            reason = restTaakToekennenGegevens.reden,
                            loggedInUser = loggedInUser
                        )
                    }
                }
            }

            `when`("assign is called from user with no permission") {
                every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny()

                val exception = shouldThrow<PolicyException> {
                    taskRestService.assignTask(restTaakToekennenGegevens)
                }

                then("it throws exception with no message") { exception.message shouldBe null }
            }
        }

        given("a task is assigned to the logged-in user themselves") {
            val restTaakToekennenGegevens = createRestTaskAssignData()
            val task = createTestTask()
            val restTask = createRestTask()
            every { loggedInUserInstance.get() } returns loggedInUser
            every { flowableTaskService.readOpenTask(restTaakToekennenGegevens.taakId) } returns task
            every {
                taskService.assignTask(
                    task = task,
                    groupId = restTaakToekennenGegevens.groepId,
                    username = loggedInUser.username,
                    reason = restTaakToekennenGegevens.reden,
                    loggedInUser = loggedInUser
                )
            } returns task
            every { restTaskConverter.toRestTask(task) } returns restTask

            `when`("the task is open and the user has permission") {
                every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny(toekennen = true)

                val result = taskRestService.assignTaskToLoggedInUser(restTaakToekennenGegevens)

                then("the task is assigned to the logged-in user") {
                    result shouldBe restTask
                    verify(exactly = 1) {
                        taskService.assignTask(
                            task = task,
                            groupId = restTaakToekennenGegevens.groepId,
                            username = loggedInUser.username,
                            reason = restTaakToekennenGegevens.reden,
                            loggedInUser = loggedInUser
                        )
                    }
                }
            }

            `when`("the user has no permission") {
                every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny()

                val exception = shouldThrow<PolicyException> {
                    taskRestService.assignTaskToLoggedInUser(restTaakToekennenGegevens)
                }

                then("it throws exception with no message") { exception.message shouldBe null }
            }
        }
    }

    context("Updating task data") {
        given("a task and task data to assign the task to the current user and sign the document") {
            val task = createTestTask()
            val restUser = createRESTUser(
                username = loggedInUser.username,
                name = loggedInUser.getFullName()
            )
            val restTaakDataKey = "fakeKey"
            val restTaakDataValue = "fakeValue"
            val signatureUUID = UUID.randomUUID()
            val restTaakData = mutableMapOf<String, Any>(
                restTaakDataKey to restTaakDataValue,
                "ondertekenen" to signatureUUID.toString()
            )
            val restTaak = createRestTask(
                behandelaar = restUser,
                taakData = restTaakData,
                toelichting = "changed"
            ).apply {
                fataledatum = LocalDate.parse("2024-03-19")
            }
            every { flowableTaskService.readOpenTask(restTaak.id!!) } returns task
            every { flowableTaskService.updateTask(task) } returns task
            every { taakVariabelenService.setTaskData(task, restTaak.taakdata) } just runs
            every { taakVariabelenService.setTaskInformation(task, null) } just runs
            every { eventingService.send(any<ScreenEvent>()) } just runs
            every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny(wijzigen = true)
            every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny(wijzigen = true)
            every { indexingService.addOrUpdateTaak(task.id) } just runs
            every { indexingService.softCommit() } just runs

            `when`("'updateTaakdata' is called with changed description and due date from user with access") {

                val restTaakReturned = taskRestService.updateTaskData(restTaak)

                then("the changes are stored") {
                    restTaakReturned shouldBe restTaak
                    verify(exactly = 1) {
                        flowableTaskService.updateTask(task)
                    }
                }

                then("the task is reindexed and soft committed, so the werklijst the user returns to finds the changes") {
                    verifyOrder {
                        indexingService.addOrUpdateTaak(task.id)
                        indexingService.softCommit()
                    }
                }

                then("the screen events are sent before the task is reindexed, so other views refresh even if indexing fails") {
                    verifyOrder {
                        eventingService.send(any<ScreenEvent>())
                        eventingService.send(any<ScreenEvent>())
                        indexingService.addOrUpdateTaak(task.id)
                    }
                }
            }
        }
        given("task data without a task id") {
            val restTask = createRestTask().apply { id = null }

            `when`("'updateTaakdata' is called") {
                val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                    taskRestService.updateTaskData(restTask)
                }

                then("the request is rejected without reading a task") {
                    inputValidationFailedException.message shouldBe "A task id is required"
                    verify(exactly = 0) { flowableTaskService.readOpenTask(any()) }
                }
            }
        }
    }

    context("Completing a task") {
        given("a task is assigned to the current user") {
            val task = createTestTask()
            val zaak = createZaak()
            val httpSession = mockk<HttpSession>()
            val historicTaskInstance = mockk<HistoricTaskInstance>()
            val signaleringEvent = slot<SignaleringEvent<*>>()
            val restUser = createRESTUser(
                username = loggedInUser.username,
                name = loggedInUser.getFullName()
            )
            val documentUUID = UUID.randomUUID()
            val verzenddatum = LocalDate.of(2026, 1, 30)
            val restTaak = createRestTask(
                behandelaar = restUser,
                taakData = mutableMapOf(
                    TAAK_DATA_DOCUMENTEN_VERZENDEN_POST to documentUUID.toString(),
                    TAAK_DATA_VERZENDDATUM to "2026-01-30"
                )
            )
            val restTaakConverted = createRestTask(
                behandelaar = restUser
            )
            val enkelvoudigInformatieObjectUUID = UUID.randomUUID()
            val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = enkelvoudigInformatieObjectUUID)

            every { loggedInUserInstance.get() } returns loggedInUser
            every { flowableTaskService.readOpenTask(restTaak.id!!) } returns task
            every { flowableTaskService.updateTask(task) } returns task
            every { zrcClientService.readZaak(restTaak.zaakUuid) } returns zaak
            every { httpSessionInstance.get() } returns httpSession
            every { httpSession.getAttribute(any<String>()) } returns null
            every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
            every {
                enkelvoudigInformatieObjectUpdateService.verzendEnkelvoudigInformatieObject(
                    enkelvoudigInformatieObjectUUID, verzenddatum, null
                )
            } just Runs
            every { taakVariabelenService.setTaskData(task, restTaak.taakdata) } just runs
            every { taakVariabelenService.setTaskInformation(task, null) } just runs
            every { flowableTaskService.completeTask(task) } returns historicTaskInstance
            every { indexingService.addOrUpdateZaakOrThrow(restTaak.zaakUuid, false) } just runs
            every { indexingService.softCommit() } just runs
            every { historicTaskInstance.id } returns restTaak.id
            every { restTaskConverter.toRestTask(historicTaskInstance) } returns restTaakConverted
            every { eventingService.send(any<ScreenEvent>()) } just runs
            every { eventingService.send(capture(signaleringEvent)) } just runs

            `when`("task is completed by a user with permissions to change tasks") {
                every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny(wijzigen = true)

                val restTaakReturned = taskRestService.completeTask(restTaak)

                then("the task is completed in Flowable") {
                    verify(exactly = 1) {
                        flowableTaskService.completeTask(task)
                    }
                }
                and("the completed task is returned") {
                    restTaakReturned shouldBe restTaakConverted
                }
                and("the index is soft committed after the zaak is reindexed, so the werklijst no longer finds the task") {
                    verifyOrder {
                        flowableTaskService.completeTask(task)
                        indexingService.addOrUpdateZaakOrThrow(restTaak.zaakUuid, false)
                        indexingService.softCommit()
                    }
                }
                and("the events and the signalering are sent before the zaak is reindexed, so an index failure does not lose them") {
                    verifyOrder {
                        flowableTaskService.completeTask(task)
                        eventingService.send(any<ScreenEvent>())
                        eventingService.send(any<ScreenEvent>())
                        eventingService.send(any<SignaleringEvent<*>>())
                        indexingService.addOrUpdateZaakOrThrow(restTaak.zaakUuid, false)
                    }
                }
                and("the behandelaar of the zaak is signalled that the user completed the task") {
                    with(signaleringEvent.captured) {
                        objectType shouldBe SignaleringType.Type.TAAK_AFGEROND
                        objectId.resource shouldBe restTaak.id
                        actor shouldBe loggedInUser.username
                    }
                }
            }

            `when`("task is completed by a user with no task permissions") {
                every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny()

                val exception = shouldThrow<PolicyException> {
                    taskRestService.completeTask(restTaak)
                }

                then("it throws exception with no message") { exception.message shouldBe null }
            }
        }

        listOf(
            "2026-01-30T00:00:00.000+01:00" to LocalDate.of(2026, 1, 30),
            "2026-01-29T23:00:00.000Z" to LocalDate.of(2026, 1, 30),
            "2026-01-30T00:00:00.000+02:00" to LocalDate.of(2026, 1, 29)
        ).forEach { (storedVerzenddatum, verzenddatumInAmsterdam) ->
            given("a document verzenden post task with the verzenddatum '$storedVerzenddatum' of an older frontend") {
                val task = createTestTask()
                val zaak = createZaak()
                val httpSession = mockk<HttpSession>()
                val historicTaskInstance = mockk<HistoricTaskInstance>()
                val documentUUID = UUID.randomUUID()
                val restTaak = createRestTask(
                    taakData = mutableMapOf(
                        TAAK_DATA_DOCUMENTEN_VERZENDEN_POST to documentUUID.toString(),
                        TAAK_DATA_VERZENDDATUM to storedVerzenddatum
                    )
                )
                val enkelvoudigInformatieObjectUUID = UUID.randomUUID()
                val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(uuid = enkelvoudigInformatieObjectUUID)

                every { loggedInUserInstance.get() } returns loggedInUser
                every { flowableTaskService.readOpenTask(restTaak.id!!) } returns task
                every { flowableTaskService.updateTask(task) } returns task
                every { zrcClientService.readZaak(restTaak.zaakUuid) } returns zaak
                every { httpSessionInstance.get() } returns httpSession
                every { httpSession.getAttribute(any<String>()) } returns null
                every { drcClientService.readEnkelvoudigInformatieobject(documentUUID) } returns enkelvoudigInformatieObject
                every {
                    enkelvoudigInformatieObjectUpdateService.verzendEnkelvoudigInformatieObject(
                        enkelvoudigInformatieObjectUUID, verzenddatumInAmsterdam, null
                    )
                } just Runs
                every { taakVariabelenService.setTaskData(task, restTaak.taakdata) } just runs
                every { taakVariabelenService.setTaskInformation(task, null) } just runs
                every { flowableTaskService.completeTask(task) } returns historicTaskInstance
                every { indexingService.addOrUpdateZaakOrThrow(restTaak.zaakUuid, false) } just runs
                every { indexingService.softCommit() } just runs
                every { historicTaskInstance.id } returns restTaak.id
                every { restTaskConverter.toRestTask(historicTaskInstance) } returns restTaak
                every { eventingService.send(any<ScreenEvent>()) } just runs
                every { eventingService.send(any<SignaleringEvent<*>>()) } just runs
                every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny(wijzigen = true)

                `when`("the task is completed") {
                    taskRestService.completeTask(restTaak)

                    then("the documents are sent on the date of that instant in Europe/Amsterdam") {
                        verify(exactly = 1) {
                            enkelvoudigInformatieObjectUpdateService.verzendEnkelvoudigInformatieObject(
                                enkelvoudigInformatieObjectUUID,
                                verzenddatumInAmsterdam,
                                null
                            )
                        }
                    }
                }
            }
        }

        given("a task and task data to assign the task to the current user and sign the document") {
            val task = createTestTask()
            val restUser = createRESTUser(
                username = loggedInUser.username,
                name = loggedInUser.getFullName()
            )
            val restTaakDataKey = "fakeKey"
            val restTaakDataValue = "fakeValue"
            val signatureUUID = UUID.randomUUID()
            val restTaakData = mutableMapOf<String, Any>(
                restTaakDataKey to restTaakDataValue,
                "ondertekenen" to signatureUUID.toString()
            )
            val restTaak = createRestTask(
                behandelaar = restUser,
                taakData = restTaakData,
            )
            val restTaakConverted = createRestTask(
                behandelaar = restUser
            )
            val zaak = createZaak()
            val historicTaskInstance = createHistoricTaskInstanceEntityImpl()
            val httpSession = mockk<HttpSession>()
            val enkelvoudigInformatieObjectUUID = UUID.randomUUID()

            every { flowableTaskService.readOpenTask(restTaak.id!!) } returns task
            every { flowableTaskService.updateTask(task) } returns task
            every { taakVariabelenService.setTaskData(task, restTaak.taakdata) } just runs
            every { taakVariabelenService.setTaskInformation(task, null) } just runs
            every { eventingService.send(any<ScreenEvent>()) } just runs
            every { eventingService.send(any<SignaleringEvent<*>>()) } just runs
            every { policyService.readTaakRechten(task) } returns createTaakRechtenAllDeny(wijzigen = true)
            every { zrcClientService.readZaak(restTaak.zaakUuid) } returns zaak
            every { flowableTaskService.completeTask(task) } returns historicTaskInstance
            every { indexingService.addOrUpdateZaakOrThrow(restTaak.zaakUuid, false) } just runs
            every { indexingService.softCommit() } just runs
            every { restTaskConverter.toRestTask(historicTaskInstance) } returns restTaakConverted
            every { httpSessionInstance.get() } returns httpSession
            // in this test we assume there was no document uploaded to the http session beforehand
            every { httpSession.getAttribute("_FILE__${restTaak.id}__$restTaakDataKey") } returns null
            every { httpSession.getAttribute("_FILE__${restTaak.id}__ondertekenen") } returns null
            every {
                enkelvoudigInformatieObjectUpdateService.ondertekenEnkelvoudigInformatieObject(
                    enkelvoudigInformatieObjectUUID
                )
            } just runs
            every { loggedInUserInstance.get() } returns loggedInUser

            `when`("the task is completed for a document that is not yet signed") {
                val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
                    url = URI("https://example.com/$enkelvoudigInformatieObjectUUID")
                )
                every {
                    drcClientService.readEnkelvoudigInformatieobject(signatureUUID)
                } returns enkelvoudigInformatieObject
                every {
                    policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
                } returns createDocumentRechtenAllDeny(wijzigen = true, ondertekenen = true)

                val restTaakReturned = taskRestService.completeTask(restTaak)

                then("the completed task is returned") {
                    restTaakReturned shouldBe restTaakConverted
                }
                and("the document is signed") {
                    verify(exactly = 1) {
                        enkelvoudigInformatieObjectUpdateService.ondertekenEnkelvoudigInformatieObject(
                            enkelvoudigInformatieObjectUUID
                        )
                    }
                }
                and("the task is completed in Flowable") {
                    verify(exactly = 1) {
                        flowableTaskService.completeTask(task)
                    }
                }
            }

            `when`("the task is completed for a document that is already signed") {
                val enkelvoudigInformatieObject = createEnkelvoudigInformatieObject(
                    url = URI("https://example.com/$enkelvoudigInformatieObjectUUID"),
                    ondertekening = createOndertekening(
                        type = SoortEnum.DIGITAAL,
                        date = ZacTime.today()
                    )
                )
                every {
                    drcClientService.readEnkelvoudigInformatieobject(signatureUUID)
                } returns enkelvoudigInformatieObject

                val exception = shouldThrow<InputValidationFailedException> {
                    taskRestService.completeTask(restTaak)
                }

                then("an exception is thrown") {
                    exception.errorCode shouldBe ErrorCode.ERROR_CODE_DOCUMENT_HAS_ALREADY_BEEN_SIGNED
                    exception.message shouldBe null
                }
            }
        }

        given("a task with a Form.io form that is not assigned to the current user") {
            val openTask = createTestTask(description = "fakeDescriptionBeforeAssignment")
            val assignedTask = createTestTask(description = "fakeDescriptionAfterAssignment")
            val restTask = createRestTask(
                behandelaar = createRESTUser(username = "fakeOtherUsername", name = "fakeOtherUserName"),
                formioFormulier = Json.createObjectBuilder().build()
            )
            val restTaskConverted = createRestTask()
            val zaak = createZaak()
            val historicTaskInstance = mockk<HistoricTaskInstance>()

            every { loggedInUserInstance.get() } returns loggedInUser
            every { flowableTaskService.readOpenTask(restTask.id!!) } returns openTask
            every { policyService.readTaakRechten(openTask) } returns createTaakRechtenAllDeny(wijzigen = true)
            every {
                flowableTaskService.assignTaskToUser(openTask.id, loggedInUser.username, "Afgesloten")
            } returns assignedTask
            every { zrcClientService.readZaak(restTask.zaakUuid) } returns zaak
            every { bpmnTaskFormRuntimeService.submit(restTask, assignedTask, zaak) } returns assignedTask
            every { flowableTaskService.completeTask(assignedTask) } returns historicTaskInstance
            every { historicTaskInstance.id } returns restTask.id
            every { indexingService.addOrUpdateZaakOrThrow(restTask.zaakUuid, false) } just runs
            every { indexingService.softCommit() } just runs
            every { restTaskConverter.toRestTask(historicTaskInstance) } returns restTaskConverted
            every { eventingService.send(any<ScreenEvent>()) } just runs
            every { eventingService.send(any<SignaleringEvent<*>>()) } just runs

            `when`("the task is completed") {
                val restTaskReturned = taskRestService.completeTask(restTask)

                then("the form data is submitted using the task returned by the assignment") {
                    // the task instance read before assigning is stale and would fail on optimistic locking
                    verify(exactly = 1) {
                        bpmnTaskFormRuntimeService.submit(restTask, assignedTask, zaak)
                        flowableTaskService.completeTask(assignedTask)
                    }
                }
                and("the completed task is returned") {
                    restTaskReturned shouldBe restTaskConverted
                }
                and("no zaakspecifieke autorisatie is granted, since completing already requires access to the zaak") {
                    verify(exactly = 0) {
                        taskService.assignTask(
                            task = any(),
                            groupId = any(),
                            username = any(),
                            reason = any(),
                            loggedInUser = any()
                        )
                    }
                }
            }
        }
    }

    context("Assigning tasks from a list") {
        given("REST taak verdeelgegevens to assign two tasks asynchronously") {
            val screenEventResourceId = "fakeScreenEventResourceId"
            val restTaakVerdelenGegevens = createRestTaskDistributeData(
                taken = listOf(
                    createRestTaskDistributeTask(),
                    createRestTaskDistributeTask()
                ),
                screenEventResourceId = screenEventResourceId
            )
            every {
                taskService.assignTasks(restTaakVerdelenGegevens.toTaskDistribution(), loggedInUser, screenEventResourceId)
            } just Runs
            every { loggedInUserInstance.get() } returns loggedInUser

            `when`("the 'verdelen vanuit lijst' function is called from user with access") {
                every {
                    policyService.readWerklijstRechten()
                } returns createWerklijstRechtenAllDeny(zakenTakenVerdelen = true)

                runTest(testDispatcher) {
                    taskRestService.assignTasksFromList(restTaakVerdelenGegevens)
                }

                then("the tasks are assigned to the group and user") {
                    verify(exactly = 1) {
                        taskService.assignTasks(restTaakVerdelenGegevens.toTaskDistribution(), loggedInUser, screenEventResourceId)
                    }
                }
            }

            `when`("the 'verdelen vanuit lijst' function is called from user with no access") {
                every { policyService.readWerklijstRechten() } returns createWerklijstRechtenAllDeny()

                val exception = shouldThrow<PolicyException> {
                    taskRestService.assignTasksFromList(restTaakVerdelenGegevens)
                }

                then("it throws exception with no message") { exception.message shouldBe null }
            }
        }
    }

    context("Releasing tasks from a list") {
        given("REST taak vrijgeven gegevens to release two tasks asynchronously") {
            val screenEventResourceId = "fakeScreenEventResourceId"
            val restTaakVrijgevenGegevens = createRestTaskReleaseData(
                taken = listOf(
                    createRestTaskDistributeTask(),
                    createRestTaskDistributeTask()
                ),
                screenEventResourceId = screenEventResourceId
            )
            val werklijstRechten = createWerklijstRechten()
            every { policyService.readWerklijstRechten() } returns werklijstRechten
            every {
                taskService.releaseTasks(
                    taskIds = restTaakVrijgevenGegevens.taken.map { it.taakId },
                    reason = restTaakVrijgevenGegevens.reden,
                    loggedInUser = loggedInUser,
                    screenEventResourceId = screenEventResourceId
                )
            } just Runs
            every { loggedInUserInstance.get() } returns loggedInUser

            `when`("the 'verdelen vanuit lijst' function is called") {
                runTest(testDispatcher) {
                    taskRestService.releaseTaskFromList(restTaakVrijgevenGegevens)
                }

                then("the tasks are assigned to the group and user") {
                    verify(exactly = 1) {
                        taskService.releaseTasks(
                    taskIds = restTaakVrijgevenGegevens.taken.map { it.taakId },
                    reason = restTaakVrijgevenGegevens.reden,
                    loggedInUser = loggedInUser,
                    screenEventResourceId = screenEventResourceId
                )
                    }
                }
            }
        }
    }

    context("Listing tasks for a zaak") {
        given("Two Flowable tasks for a zaak") {
            val zaak = createZaak()
            val tasks = listOf(
                createTestTask(id = "fakeId1"),
                createTestTask(id = "fakeId2")
            )
            val restTasks = listOf(
                createRestTask(id = "fakeId1"),
                createRestTask(id = "fakeId2")
            )
            val loggedInUser = createLoggedInUser()
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = zaak,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = any()
                ).canLezen
            } returns true
            every { taskService.listTasksForZaak(zaak.uuid) } returns tasks
            every { restTaskConverter.toRestTasks(tasks, any()) } returns restTasks
            every { loggedInUserInstance.get() } returns loggedInUser

            `when`("the tasks are listed for this zaak") {
                val returnedRestTasks = taskRestService.listTasksForZaak(zaak.uuid)

                then("the tasks are returned") {
                    returnedRestTasks shouldBe restTasks
                    verify(exactly = 1) {
                        taskService.listTasksForZaak(zaak.uuid)
                    }
                }
            }
        }

        given("a zaak with two taken") {
            val zaak = createZaak()
            val tasks = listOf(
                createTestTask(id = "fakeId1"),
                createTestTask(id = "fakeId2")
            )
            val restTasks = listOf(
                createRestTask(id = "fakeId1"),
                createRestTask(id = "fakeId2")
            )
            val loggedInUser = createLoggedInUser()
            val zaakAutorisatieGegevensForPolicy = slot<ZaakAutorisatieGegevens>()
            val zaakAutorisatieGegevensForConverter = slot<ZaakAutorisatieGegevens>()
            every { zrcClientService.readZaak(zaak.uuid) } returns zaak
            every { zrcClientService.listZaakeigenschappen(zaak.uuid) } returns emptyList()
            every {
                policyService.readZaakRechten(
                    zaak = zaak,
                    loggedInUser = loggedInUser,
                    zaakAutorisatieGegevens = capture(zaakAutorisatieGegevensForPolicy)
                )
            } returns createZaakRechten(lezen = true)
            every { taskService.listTasksForZaak(zaak.uuid) } returns tasks
            every { restTaskConverter.toRestTasks(tasks, capture(zaakAutorisatieGegevensForConverter)) } returns restTasks
            every { loggedInUserInstance.get() } returns loggedInUser

            `when`("the taken of the zaak are listed") {
                taskRestService.listTasksForZaak(zaak.uuid)

                then("Open Zaak is asked only once whether the zaak is zaakspecifiek geautoriseerd") {
                    verify(exactly = 1) { zrcClientService.listZaakeigenschappen(zaak.uuid) }
                }

                and("the policy check and the conversion of the taken use the same zaakspecifieke autorisatie data") {
                    zaakAutorisatieGegevensForConverter.captured shouldBeSameInstanceAs
                        zaakAutorisatieGegevensForPolicy.captured
                }
            }
        }
    }

    context("Reading a task") {
        given("A valid task ID with an open task and a REST task with a form.io form") {
            val taskId = "validTaskId"
            val zaakUuid = UUID.randomUUID()
            val taskInfo = createTestTask(
                id = taskId,
                caseVariables = mapOf(
                    "zaakUUID" to zaakUuid
                )
            )
            val restTask = createRestTask(
                id = taskId,
                zaakUuid = zaakUuid,
                formioFormulier = Json.createReader("{}".reader()).readObject()
            )
            every { loggedInUserInstance.get() } returns loggedInUser
            every { signaleringService.deleteSignaleringen(any()) } returns 2
            every { flowableTaskService.readTask(taskId) } returns taskInfo
            every { policyService.readTaakRechten(taskInfo).canLezen } returns true
            every { restTaskConverter.toRestTask(taskInfo) } returns restTask
            every { bpmnTaskFormRuntimeService.renderFormioFormulier(restTask) } returns restTask.formioFormulier
            every { zaakVariabelenService.readProcessZaakdata(zaakUuid) } returns mapOf(
                "fakeKey" to "fakeValue"
            )

            `when`("readTask is called") {
                val result = taskRestService.readTask(taskId)

                then("signaleringen are deleted and the task is returned with rendered forms and added zaakdata") {
                    result shouldBe restTask
                    verify(exactly = 2) {
                        signaleringService.deleteSignaleringen(any())
                    }
                    verify(exactly = 1) {
                        bpmnTaskFormRuntimeService.renderFormioFormulier(restTask)
                    }
                }
            }
        }

        given("An invalid task ID") {
            val taskId = "invalidTaskId"
            every { flowableTaskService.readTask(taskId) } throws TaskNotFoundException("Task not found")

            `when`("readTask is called") {
                val exception = shouldThrow<TaskNotFoundException> {
                    taskRestService.readTask(taskId)
                }

                then("a TaskNotFoundException is thrown") {
                    exception.message shouldBe "Task not found"
                }
            }
        }
    }
    given("a task form attachment upload") {
        val httpSession = mockk<HttpSession>()
        val uuid = UUID.randomUUID()

        `when`("it carries no file at all") {
            val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                taskRestService.uploadFile(field = "fakeField", uuid = uuid, data = RestFileUpload())
            }

            then("it is refused, so that submitting the task cannot fail on a missing attachment") {
                inputValidationFailedException.message shouldBe "An empty document cannot be uploaded"
                verify(exactly = 0) { httpSession.setAttribute(any<String>(), any()) }
            }
        }

        `when`("it carries an empty file") {
            val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                taskRestService.uploadFile(
                    field = "fakeField",
                    uuid = uuid,
                    data = RestFileUpload(file = ByteArray(0), filename = "fakeFileName.pdf")
                )
            }

            then("it is refused as well") {
                inputValidationFailedException.message shouldBe "An empty document cannot be uploaded"
                verify(exactly = 0) { httpSession.setAttribute(any<String>(), any()) }
            }
        }

        `when`("it carries a file within the in-memory maximum") {
            every { httpSessionInstance.get() } returns httpSession
            every { httpSession.setAttribute(any<String>(), any()) } just runs

            taskRestService.uploadFile(
                field = "fakeField",
                uuid = uuid,
                data = RestFileUpload(file = "fakeContent".toByteArray(), filename = "fakeFileName.pdf")
            )

            then("it is kept in the session until the task is submitted") {
                verify(exactly = 1) { httpSession.setAttribute("_FILE__${uuid}__fakeField", any()) }
            }
        }
    }

    context("Running a batch task operation as the user that started it") {
        given("a batch task assignment whose user session ends before the coroutine runs") {
            val screenEventResourceId = "fakeScreenEventResourceId"
            val restTaakVerdelenGegevens = createRestTaskDistributeData(
                taken = listOf(createRestTaskDistributeTask()),
                screenEventResourceId = screenEventResourceId
            )
            every { policyService.readWerklijstRechten() } returns createWerklijstRechten()
            var userInContextDuringAssignment: LoggedInUser? = null
            every { taskService.assignTasks(any(), any(), any()) } answers {
                userInContextDuringAssignment = LoggedInUserProvider.asyncContextUser.get()
            }

            `when`("the 'verdelen vanuit lijst' function is called") {
                var isSessionEnded = false
                every { loggedInUserInstance.get() } answers {
                    if (isSessionEnded) LoggedInUserProvider.FUNCTIONEEL_GEBRUIKER else loggedInUser
                }

                runTest(testDispatcher) {
                    taskRestService.assignTasksFromList(restTaakVerdelenGegevens)
                    isSessionEnded = true
                    advanceUntilIdle()
                }

                then("the tasks are assigned as the user that started the batch") {
                    verify(exactly = 1) {
                        taskService.assignTasks(restTaakVerdelenGegevens.toTaskDistribution(), loggedInUser, screenEventResourceId)
                    }
                }

                and("the coroutine carries that user, so its ZGW calls run as that user too") {
                    userInContextDuringAssignment shouldBe loggedInUser
                }
            }
        }

        given("a batch task release whose user session ends before the coroutine runs") {
            val screenEventResourceId = "fakeScreenEventResourceId"
            val restTaakVrijgevenGegevens = createRestTaskReleaseData(
                taken = listOf(createRestTaskDistributeTask()),
                screenEventResourceId = screenEventResourceId
            )
            every { policyService.readWerklijstRechten() } returns createWerklijstRechten()
            var userInContextDuringRelease: LoggedInUser? = null
            every { taskService.releaseTasks(
                    taskIds = any(),
                    reason = any(),
                    loggedInUser = any(),
                    screenEventResourceId = any()
                ) } answers {
                userInContextDuringRelease = LoggedInUserProvider.asyncContextUser.get()
            }

            `when`("the 'vrijgeven vanuit lijst' function is called") {
                var isSessionEnded = false
                every { loggedInUserInstance.get() } answers {
                    if (isSessionEnded) LoggedInUserProvider.FUNCTIONEEL_GEBRUIKER else loggedInUser
                }

                runTest(testDispatcher) {
                    taskRestService.releaseTaskFromList(restTaakVrijgevenGegevens)
                    isSessionEnded = true
                    advanceUntilIdle()
                }

                then("the tasks are released as the user that started the batch") {
                    verify(exactly = 1) {
                        taskService.releaseTasks(
                    taskIds = restTaakVrijgevenGegevens.taken.map { it.taakId },
                    reason = restTaakVrijgevenGegevens.reden,
                    loggedInUser = loggedInUser,
                    screenEventResourceId = screenEventResourceId
                )
                    }
                }

                and("the coroutine carries that user, so its ZGW calls run as that user too") {
                    userInContextDuringRelease shouldBe loggedInUser
                }
            }
        }
    }
})
