/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.converter

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAKTYPE_UUID
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_IDENTIFICATIE
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.identity.IdentityLookupContext
import nl.info.zac.identity.IdentityLookupSource
import nl.info.zac.identity.IdentityService
import nl.info.zac.identity.model.createGroup
import nl.info.zac.identity.model.createUser
import nl.info.zac.search.ReindexSupportService
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.createZaakAutorisatieGegevens
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.task.model.TaakStatus
import org.flowable.identitylink.api.IdentityLinkInfo
import org.flowable.identitylink.api.IdentityLinkType
import org.flowable.task.api.Task
import org.flowable.task.api.TaskInfo
import java.time.Instant
import java.util.Date
import java.util.UUID

class TaakZoekObjectConverterTest : BehaviorSpec({
    val identityService = mockk<IdentityService>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val ztcClientService = mockk<ZtcClientService>()
    val zrcClientService = mockk<ZrcClientService>()
    val reindexSupportService = mockk<ReindexSupportService>()

    val taakZoekObjectConverter = TaakZoekObjectConverter(
        identityService = identityService,
        flowableTaskService = flowableTaskService,
        ztcClientService = ztcClientService,
        zrcClientService = zrcClientService,
        reindexSupportService = reindexSupportService
    )

    afterEach { checkUnnecessaryStub() }

    context("supports") {
        given("any ZoekObjectType") {
            `when`("supports is called with ZoekObjectType.TAAK") {
                then("it returns true") {
                    taakZoekObjectConverter.supports(ZoekObjectType.TAAK) shouldBe true
                }
            }

            `when`("supports is called with ZoekObjectType.ZAAK") {
                then("it returns false") {
                    taakZoekObjectConverter.supports(ZoekObjectType.ZAAK) shouldBe false
                }
            }

            `when`("supports is called with ZoekObjectType.DOCUMENT") {
                then("it returns false") {
                    taakZoekObjectConverter.supports(ZoekObjectType.DOCUMENT) shouldBe false
                }
            }
        }
    }

    context("convert") {
        val fakeTaskId = "fakeTaskId"
        val zaakUUID = UUID.randomUUID()
        val zaaktypeUUID = UUID.randomUUID()

        given("a task with an assignee, a group, a creation time, a claim time and a due date") {
            val taskInfo = mockk<Task>()
            val createTime = Date.from(Instant.parse("2026-03-10T09:00:00Z"))
            val claimTime = Date.from(Instant.parse("2026-03-11T10:00:00Z"))
            val dueDate = Date.from(Instant.parse("2026-03-20T00:00:00Z"))
            val zaak = createZaak()
            val zaakType = createZaakType(
                uri = zaak.zaaktype,
                identification = "fakeZaaktypeIdentificatie"
            )
            val candidateIdentityLink = mockk<IdentityLinkInfo>()

            every { flowableTaskService.readTask(fakeTaskId) } returns taskInfo
            every { taskInfo.id } returns fakeTaskId
            every { taskInfo.scopeType } returns null
            every { taskInfo.processVariables } returns mapOf(
                VAR_ZAAK_UUID to zaakUUID,
                VAR_ZAAK_IDENTIFICATIE to "fakeZaakIdentificatie",
                VAR_ZAAKTYPE_UUID to zaaktypeUUID
            )
            every { taskInfo.taskLocalVariables } returns emptyMap()
            every { zrcClientService.readZaak(zaakUUID) } returns zaak
            every { ztcClientService.readZaaktype(zaaktypeUUID) } returns zaakType
            every { reindexSupportService.zaakAutorisatieGegevens(zaakUUID) } returns createZaakAutorisatieGegevens(
                isZaakspecifiekGeautoriseerd = true,
                geautoriseerdeMedewerkers = listOf(
                    "fakeZaakBehandelaarId",
                    "fakeZaakspecifiekGeautoriseerdeMedewerkerId"
                )
            )

            every { taskInfo.name } returns "fakeTaskName"
            every { taskInfo.description } returns "fakeToelichting"
            every { taskInfo.createTime } returns createTime
            every { taskInfo.claimTime } returns claimTime
            every { taskInfo.dueDate } returns dueDate
            every { taskInfo.assignee } returns "fakeAssigneeId"

            every { candidateIdentityLink.type } returns IdentityLinkType.CANDIDATE
            every { candidateIdentityLink.groupId } returns "fakeGroupId"
            every { taskInfo.identityLinks } returns listOf(candidateIdentityLink)

            every {
                identityService.readUser(
                    username = "fakeAssigneeId",
                    context = IdentityLookupContext(
                        source = IdentityLookupSource.TAAK,
                        zaakIdentificatie = "fakeZaakIdentificatie",
                        taakId = fakeTaskId
                    )
                )
            } returns createUser(
                username = "fakeAssigneeId",
                firstName = "Fake",
                lastName = "User",
                fullName = "Fake User"
            )
            every {
                identityService.readGroup(
                    groupId = "fakeGroupId",
                    context = IdentityLookupContext(
                        source = IdentityLookupSource.TAAK,
                        zaakIdentificatie = "fakeZaakIdentificatie",
                        taakId = fakeTaskId
                    )
                )
            } returns createGroup(
                id = "fakeGroupId",
                name = "Fake Group"
            )

            `when`("convert is called") {
                val taakZoekObject = taakZoekObjectConverter.convert(fakeTaskId)

                then("all fields are correctly populated") {
                    taakZoekObject.getObjectId() shouldBe fakeTaskId
                    taakZoekObject.getType() shouldBe ZoekObjectType.TAAK
                    taakZoekObject.naam shouldBe "fakeTaskName"
                    taakZoekObject.toelichting shouldBe "fakeToelichting"
                    taakZoekObject.creatiedatum shouldBe createTime
                    taakZoekObject.toekenningsdatum shouldBe claimTime
                    taakZoekObject.fataledatum shouldBe dueDate
                    taakZoekObject.zaakUUID shouldBe zaakUUID.toString()
                    taakZoekObject.zaakIdentificatie shouldBe "fakeZaakIdentificatie"
                    taakZoekObject.zaaktypeIdentificatie shouldBe "fakeZaaktypeIdentificatie"
                    taakZoekObject.isToegekend shouldBe true
                    taakZoekObject.behandelaarGebruikersnaam shouldBe "fakeAssigneeId"
                    taakZoekObject.groepID shouldBe "fakeGroupId"
                    taakZoekObject.isZaakspecifiekGeautoriseerd shouldBe true
                    taakZoekObject.getStatus() shouldBe TaakStatus.TOEGEKEND
                }

                and(
                    "every geautoriseerde medewerker of the zaak the taak belongs to is recorded separately " +
                        "from the taak's own behandelaar, so that a medewerker holding only the " +
                        "'Zaakspecifiek geautoriseerde medewerker' rol can find the taak"
                ) {
                    taakZoekObject.zaakGeautoriseerdeMedewerkers shouldBe listOf(
                        "fakeZaakBehandelaarId",
                        "fakeZaakspecifiekGeautoriseerdeMedewerkerId"
                    )
                }
            }
        }

        given("a task without an assignee or group") {
            val taskInfo = mockk<Task>()
            val zaak = createZaak()
            val zaakType = createZaakType(uri = zaak.zaaktype)

            every { flowableTaskService.readTask(fakeTaskId) } returns taskInfo
            every { taskInfo.id } returns fakeTaskId
            every { taskInfo.scopeType } returns null
            every { taskInfo.processVariables } returns mapOf(
                VAR_ZAAK_UUID to zaakUUID,
                VAR_ZAAK_IDENTIFICATIE to "fakeZaakIdentificatie",
                VAR_ZAAKTYPE_UUID to zaaktypeUUID
            )
            every { taskInfo.taskLocalVariables } returns emptyMap()
            every { zrcClientService.readZaak(zaakUUID) } returns zaak
            every { ztcClientService.readZaaktype(zaaktypeUUID) } returns zaakType
            every { reindexSupportService.zaakAutorisatieGegevens(zaakUUID) } returns ZaakAutorisatieGegevens(
                isZaakspecifiekGeautoriseerd = false
            ) {
                error("the geautoriseerde medewerkers of a zaak that is not zaakspecifiek geautoriseerd are never resolved")
            }

            every { taskInfo.name } returns "fakeTaskName"
            every { taskInfo.description } returns null
            every { taskInfo.createTime } returns null
            every { taskInfo.claimTime } returns null
            every { taskInfo.dueDate } returns null
            every { taskInfo.assignee } returns null
            every { taskInfo.identityLinks } returns emptyList()

            `when`("convert is called") {
                val taakZoekObject = taakZoekObjectConverter.convert(fakeTaskId)

                then("assignee and group fields are null and isToegekend is false") {
                    taakZoekObject.behandelaarNaam.shouldBeNull()
                    taakZoekObject.behandelaarGebruikersnaam.shouldBeNull()
                    taakZoekObject.groepID.shouldBeNull()
                    taakZoekObject.groepNaam.shouldBeNull()
                    taakZoekObject.isToegekend shouldBe false
                    taakZoekObject.isZaakspecifiekGeautoriseerd shouldBe false
                    taakZoekObject.getStatus() shouldBe TaakStatus.NIET_TOEGEKEND
                }

                and("no geautoriseerde medewerkers are recorded, because the zaak is not zaakspecifiek geautoriseerd") {
                    taakZoekObject.zaakGeautoriseerdeMedewerkers shouldBe emptyList()
                }
            }
        }

        given(
            "an already-retrieved zaak with a completed (non-Task) task, converted via the " +
                "zaak-driven combined reindex entry point"
        ) {
            val taskInfo = mockk<TaskInfo>()
            val zaak = createZaak()
            val zaakType = createZaakType(uri = zaak.zaaktype)

            every { flowableTaskService.readTask(fakeTaskId) } returns taskInfo
            every { taskInfo.id } returns fakeTaskId
            every { taskInfo.scopeType } returns null
            every { taskInfo.processVariables } returns mapOf(
                VAR_ZAAK_UUID to zaak.uuid,
                VAR_ZAAK_IDENTIFICATIE to "fakeZaakIdentificatie",
                VAR_ZAAKTYPE_UUID to zaaktypeUUID
            )
            every { taskInfo.taskLocalVariables } returns emptyMap()
            every { ztcClientService.readZaaktype(zaaktypeUUID) } returns zaakType
            every { taskInfo.name } returns "fakeTaskName"
            every { taskInfo.description } returns null
            every { taskInfo.createTime } returns null
            every { taskInfo.claimTime } returns null
            every { taskInfo.dueDate } returns null
            every { taskInfo.assignee } returns null
            every { taskInfo.identityLinks } returns emptyList()

            `when`("convert is called with the zaak supplied directly") {
                val taakZoekObject = taakZoekObjectConverter.convert(
                    id = fakeTaskId,
                    zaak = zaak,
                    zaakAutorisatieGegevens = { createZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd = true) }
                )

                then("the taak zoek object still resolves its zaak fields from the supplied zaak") {
                    taakZoekObject.zaakUUID shouldBe zaak.uuid.toString()
                    taakZoekObject.zaakOmschrijving shouldBe zaak.omschrijving
                    taakZoekObject.isZaakspecifiekGeautoriseerd shouldBe true
                    taakZoekObject.getStatus() shouldBe TaakStatus.AFGEROND
                }

                then("the zaak is never read again from the ZRC API, since it was already supplied") {
                    verify(exactly = 0) { zrcClientService.readZaak(any<UUID>()) }
                }
            }
        }
    }
})
