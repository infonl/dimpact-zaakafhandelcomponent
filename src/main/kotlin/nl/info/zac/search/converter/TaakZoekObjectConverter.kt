/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.converter

import jakarta.inject.Inject
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.flowable.task.readTaskData
import nl.info.zac.flowable.task.readTaskInformation
import nl.info.zac.flowable.task.readZaakIdentificatie
import nl.info.zac.flowable.task.readZaakUUID
import nl.info.zac.flowable.task.readZaaktypeUUID
import nl.info.zac.flowable.util.taakStatus
import nl.info.zac.identity.IdentityLookupContext
import nl.info.zac.identity.IdentityLookupSource
import nl.info.zac.identity.IdentityService
import nl.info.zac.identity.model.getFullName
import nl.info.zac.search.ReindexCache
import nl.info.zac.search.ReindexSupportService
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.zoekobject.TaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import org.flowable.identitylink.api.IdentityLinkInfo
import org.flowable.identitylink.api.IdentityLinkType
import org.flowable.task.api.TaskInfo
import java.util.UUID

class TaakZoekObjectConverter @Inject constructor(
    private val identityService: IdentityService,
    private val flowableTaskService: FlowableTaskService,
    private val ztcClientService: ZtcClientService,
    private val zrcClientService: ZrcClientService,
    private val reindexSupportService: ReindexSupportService
) : ZoekObjectConverter<TaakZoekObject> {

    override fun convert(id: String): TaakZoekObject =
        convert(id, reindexSupportService::zaakAutorisatieGegevens)

    /**
     * Converts [id], looking up the zaak-level data through [zaakAutorisatieGegevens] instead of always
     * deriving it directly. Used by [nl.info.zac.search.IndexingService] to memoize that lookup per zaak
     * UUID across the taken of one zaak.
     */
    override fun convert(
        id: String,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache?
    ): TaakZoekObject = convert(flowableTaskService.readTask(id), zaakAutorisatieGegevens, reindexCache)

    /**
     * Converts the already-retrieved [taskInfo], which must include its variables and identity links.
     */
    fun convert(
        taskInfo: TaskInfo,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache?
    ): TaakZoekObject {
        val zaakUUID = readZaakUUID(taskInfo)
        val zaak = reindexCache?.readZaak(zaakUUID) { zrcClientService.readZaak(zaakUUID) }
            ?: zrcClientService.readZaak(zaakUUID)
        return convert(
            id = taskInfo.id,
            taskInfo = taskInfo,
            zaak = zaak,
            zaakAutorisatieGegevens = zaakAutorisatieGegevens,
            reindexCache = reindexCache
        )
    }

    /**
     * Converts [id], using the already-retrieved [zaak] instead of reading it again via
     * [ZrcClientService.readZaak]. Used by [nl.info.zac.search.IndexingService]'s zaak-driven combined
     * reindex, which already retrieved [zaak] for its own [nl.info.zac.search.model.zoekobject.ZaakZoekObject]
     * conversion.
     */
    fun convert(
        id: String,
        zaak: Zaak,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache? = null
    ): TaakZoekObject =
        convert(
            id = id,
            taskInfo = flowableTaskService.readTask(id),
            zaak = zaak,
            zaakAutorisatieGegevens = zaakAutorisatieGegevens,
            reindexCache = reindexCache
        )

    override fun supports(objectType: ZoekObjectType) = objectType == ZoekObjectType.TAAK

    private fun convert(
        id: String,
        taskInfo: TaskInfo,
        zaak: Zaak,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache?
    ): TaakZoekObject {
        // read from the task's own zaakUUID variable, not zaak.uuid, so that a taak's zaak reference
        // is always taken from the taak itself, even if [zaak] were ever supplied for a different zaak
        val zaakUUID = readZaakUUID(taskInfo)
        val zaaktype = ztcClientService.readZaaktype(readZaaktypeUUID(taskInfo))
        val zaakIdentificatie = readZaakIdentificatie(taskInfo)
        val identityLookupContext = IdentityLookupContext(
            source = IdentityLookupSource.TAAK,
            zaakIdentificatie = zaakIdentificatie,
            taakId = id
        )
        return TaakZoekObject(
            id = id,
            type = ZoekObjectType.TAAK.name
        ).apply {
            naam = taskInfo.name
            creatiedatum = taskInfo.createTime
            toekenningsdatum = taskInfo.claimTime
            fataledatum = taskInfo.dueDate
            toelichting = taskInfo.description
            setStatus(taskInfo.taakStatus())
            zaaktypeIdentificatie = zaaktype.identificatie
            zaaktypeOmschrijving = zaaktype.omschrijving
            zaaktypeUuid = zaaktype.url.extractUuid().toString()
            this.zaakUUID = zaakUUID.toString()
            this.zaakIdentificatie = zaakIdentificatie
            zaakOmschrijving = zaak.omschrijving
            zaakToelichting = zaak.toelichting
            zaakAutorisatieGegevens(zaakUUID).let { gegevens ->
                this.isZaakspecifiekGeautoriseerd = gegevens.isZaakspecifiekGeautoriseerd
                zaakGeautoriseerdeMedewerkers = if (gegevens.isZaakspecifiekGeautoriseerd) {
                    gegevens.geautoriseerdeMedewerkers
                } else {
                    emptyList()
                }
            }
            taakData = readTaskData(taskInfo).entries.map { "${it.key}|${it.value}" }
            taakInformatie = readTaskInformation(taskInfo).entries.map { "${it.key}|${it.value}" }
            taskInfo.assignee?.let { username ->
                val readUser = { identityService.readUser(username = username, context = identityLookupContext) }
                (reindexCache?.readUser(username, readUser) ?: readUser()).let { user ->
                    behandelaarNaam = user.getFullName()
                    behandelaarGebruikersnaam = user.username
                }
                isToegekend = true
            }
            extractGroupId(taskInfo.identityLinks)?.let { groupId ->
                val readGroup = { identityService.readGroup(groupId = groupId, context = identityLookupContext) }
                (reindexCache?.readGroup(groupId, readGroup) ?: readGroup()).let { group ->
                    groepID = group.name
                    groepNaam = group.description
                }
            }
        }
    }

    private fun extractGroupId(identityLinks: List<IdentityLinkInfo>): String? =
        identityLinks.firstOrNull { it.type == IdentityLinkType.CANDIDATE }?.groupId
}
