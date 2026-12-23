/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import jakarta.inject.Inject
import jakarta.inject.Singleton
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.EnkelvoudigInformatieobjectListParameters
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.log.ZacLogger
import nl.info.zac.search.converter.DocumentZoekObjectConverter
import nl.info.zac.search.converter.TaakZoekObjectConverter
import nl.info.zac.search.converter.ZaakZoekObjectConverter
import nl.info.zac.search.log.ReindexEvent
import nl.info.zac.search.log.ReindexProgress
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.util.AllOpen
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal data class ReindexScope(val shouldIncludeTaken: Boolean, val shouldIncludeDocumenten: Boolean)

/**
 * Reindexes `ZAAK` together with, when requested, `TAAK` and/or `DOCUMENT` as one zaak-driven combined pass,
 * retrieving each zaak from ZGW at most once and reusing it for the zaak's own reindex as well as its open
 * taken and its linked documenten.
 */
@Singleton
@AllOpen
@Suppress("TooManyFunctions")
class ZaakGedrevenReindexService @Inject constructor(
    private val reindexSupportService: ReindexSupportService,
    private val zrcClientService: ZrcClientService,
    private val drcClientService: DrcClientService,
    private val flowableTaskService: FlowableTaskService,
    private val documentZoekObjectConverter: DocumentZoekObjectConverter,
    private val zaakZoekObjectConverter: ZaakZoekObjectConverter,
    private val taakZoekObjectConverter: TaakZoekObjectConverter
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ZaakGedrevenReindexService::class)
    }

    private data class ZakenTakenDocumentenCounts(
        val zaakCounts: ReindexCounts = ReindexCounts(),
        val takenCounts: ReindexCounts = ReindexCounts(),
        val documentenCounts: ReindexCounts = ReindexCounts()
    ) {
        operator fun plus(other: ZakenTakenDocumentenCounts) =
            ZakenTakenDocumentenCounts(
                zaakCounts + other.zaakCounts,
                takenCounts + other.takenCounts,
                documentenCounts + other.documentenCounts
            )
    }

    private data class ReindexZaakTakenDocumentenOutcome(
        val zaakOutcome: ConversionOutcome,
        val takenOutcomes: List<ConversionOutcome>,
        val documentenOutcomes: List<ConversionOutcome>
    )

    private data class TaakDocumentReindexPlan(
        val numberOfTasks: Long?,
        val numberOfInformatieobjecten: Int?,
        val effectiveScope: ReindexScope
    )

    /**
     * Reindexes `ZAAK` together with, when requested by [scope], `TAAK` and/or `DOCUMENT`, retrieving each
     * zaak from ZGW at most once and reusing it for the zaak's own reindex as well as its open taken and
     * its linked documenten (see [reindexZaakTakenDocumenten]), instead of each taak/document independently
     * retrieving the same zaak again.
     *
     * When the zaak count cannot be determined, `ZAAK` is reported as aborted (as
     * [ReindexSupportService.reindexAllZaken] does on its own), and `TAAK`/`DOCUMENT` fall back to their
     * existing independent [ReindexSupportService.reindexAllTaken]/[ReindexSupportService.reindexAllInformatieobjecten]
     * passes for this run instead of being skipped, consistent with `solr-reindexing-observability`'s
     * "remaining object types still reindex" behavior.
     *
     * When the zaak count succeeds but the `TAAK` and/or `DOCUMENT` count fails, that object type is left
     * untouched for this run - neither deleted nor repopulated - and reported as aborted, the same way
     * [ReindexSupportService.reindexAllTaken]/[ReindexSupportService.reindexAllInformatieobjecten] abort
     * without touching existing data when their own count fails.
     *
     * @return `true` if every reindexed object type finished, `false` if any of them was aborted
     */
    internal fun reindex(scope: ReindexScope): Boolean {
        LOG.info(reindexSupportService.reindexStarted(ZoekObjectType.ZAAK))
        if (scope.shouldIncludeTaken) LOG.info(reindexSupportService.reindexStarted(ZoekObjectType.TAAK))
        if (scope.shouldIncludeDocumenten) LOG.info(reindexSupportService.reindexStarted(ZoekObjectType.DOCUMENT))

        val numberOfZaken = reindexSupportService.continueOnExceptions(ZoekObjectType.ZAAK) { countZaken() }
        if (numberOfZaken == null) {
            return reindexFallback(scope)
        }

        val plan = determineTaakDocumentReindexPlan(scope)

        reindexSupportService.deleteExistingEntities(ZoekObjectType.ZAAK)
        if (plan.effectiveScope.shouldIncludeTaken) reindexSupportService.deleteExistingEntities(ZoekObjectType.TAAK)
        if (plan.effectiveScope.shouldIncludeDocumenten) reindexSupportService.deleteExistingEntities(ZoekObjectType.DOCUMENT)

        // tracks which informatieobjecten the zaak-driven stage already indexed, so the orphan sweep
        // below does not reconvert them
        val alreadyIndexedInformatieobjectUUIDs = ConcurrentHashMap.newKeySet<UUID>()
        val reindexCache = ReindexCache()
        val counts = reindexSupportService.reindexZakenPages(numberOfZaken) { pageNumber ->
            reindexPage(
                pageNumber = pageNumber,
                totalCount = numberOfZaken,
                scope = plan.effectiveScope,
                alreadyIndexedInformatieobjectUUIDs = alreadyIndexedInformatieobjectUUIDs,
                reindexCache = reindexCache
            )
        }.fold(ZakenTakenDocumentenCounts(), ZakenTakenDocumentenCounts::plus)

        return listOfNotNull(
            reindexSupportService.finishReindex(
                ZoekObjectType.ZAAK,
                ReindexSummary(counts.zaakCounts.successCount, counts.zaakCounts.skippedCount, numberOfZaken)
            ),
            if (scope.shouldIncludeTaken) {
                reindexSupportService.finishReindex(
                    ZoekObjectType.TAAK,
                    plan.numberOfTasks?.let {
                        ReindexSummary(counts.takenCounts.successCount, counts.takenCounts.skippedCount, it.toInt())
                    }
                )
            } else {
                null
            },
            if (scope.shouldIncludeDocumenten) {
                reindexSupportService.finishReindex(
                    ZoekObjectType.DOCUMENT,
                    plan.numberOfInformatieobjecten?.let { total ->
                        val documentenCounts = counts.documentenCounts +
                            reindexInformatieobjectenOrphanSweep(total, alreadyIndexedInformatieobjectUUIDs, reindexCache)
                        ReindexSummary(documentenCounts.successCount, documentenCounts.skippedCount, total)
                    }
                )
            } else {
                null
            }
        ).all { it }
    }

    /**
     * Determines the `TAAK`/`DOCUMENT` counts for the combined zaak-driven pass, and the [ReindexScope]
     * that should actually be reindexed for this run - only the parts of [requestedScope] whose own count
     * succeeded, so a count failure leaves that type untouched.
     */
    private fun determineTaakDocumentReindexPlan(requestedScope: ReindexScope): TaakDocumentReindexPlan {
        val numberOfTasks = if (requestedScope.shouldIncludeTaken) {
            reindexSupportService.continueOnExceptions(ZoekObjectType.TAAK) { flowableTaskService.countOpenTasks() }
        } else {
            null
        }
        val numberOfInformatieobjecten = if (requestedScope.shouldIncludeDocumenten) {
            reindexSupportService.continueOnExceptions(ZoekObjectType.DOCUMENT) { countInformatieobjecten() }
        } else {
            null
        }
        if (requestedScope.shouldIncludeTaken && numberOfTasks == null) {
            LOG.warning(ReindexEvent.ReindexCountNotFound(objectType = ZoekObjectType.TAAK))
        }
        if (requestedScope.shouldIncludeDocumenten && numberOfInformatieobjecten == null) {
            LOG.warning(ReindexEvent.ReindexCountNotFound(objectType = ZoekObjectType.DOCUMENT))
        }
        return TaakDocumentReindexPlan(
            numberOfTasks = numberOfTasks,
            numberOfInformatieobjecten = numberOfInformatieobjecten,
            effectiveScope = ReindexScope(
                shouldIncludeTaken = requestedScope.shouldIncludeTaken && numberOfTasks != null,
                shouldIncludeDocumenten = requestedScope.shouldIncludeDocumenten && numberOfInformatieobjecten != null
            )
        )
    }

    /**
     * Falls back to [ReindexSupportService.reindexAllTaken]/[ReindexSupportService.reindexAllInformatieobjecten]
     * for whichever of [scope]'s `TAAK`/`DOCUMENT` were requested, since the zaak count being unavailable
     * means there is no zaak-driven pass for them to be part of.
     *
     * @return always `false`, since `ZAAK` itself is aborted
     */
    private fun reindexFallback(scope: ReindexScope): Boolean {
        LOG.warning(ReindexEvent.ReindexCountNotFound(objectType = ZoekObjectType.ZAAK))
        reindexSupportService.finishReindex(ZoekObjectType.ZAAK, null)
        if (scope.shouldIncludeTaken) {
            reindexSupportService.finishReindex(ZoekObjectType.TAAK, reindexSupportService.reindexAllTaken())
        }
        if (scope.shouldIncludeDocumenten) {
            reindexSupportService.finishReindex(ZoekObjectType.DOCUMENT, reindexSupportService.reindexAllInformatieobjecten())
        }
        return false
    }

    private fun countZaken(): Int =
        zrcClientService.listZakenUuids(
            reindexSupportService.zaakListParameters(ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS)
        ).count()

    private fun countInformatieobjecten(): Int =
        drcClientService.listEnkelvoudigInformatieObjecten(
            EnkelvoudigInformatieobjectListParameters().apply { page = ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS }
        ).count()

    private fun reindexPage(
        pageNumber: Int,
        totalCount: Int,
        scope: ReindexScope,
        alreadyIndexedInformatieobjectUUIDs: MutableSet<UUID>,
        reindexCache: ReindexCache
    ): ZakenTakenDocumentenCounts {
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        val zakenWithRelations = reindexSupportService.findZakenWithRelations(pageNumber)
        val zaakUUIDs = zakenWithRelations?.map { it.zaak.uuid }
            ?: zrcClientService.listZakenUuids(reindexSupportService.zaakListParameters(pageNumber)).results().map { it.uuid }
        val zakenWithRelationsByUUID = zakenWithRelations.orEmpty().associateBy { it.zaak.uuid }
        if (scope.shouldIncludeDocumenten) {
            reindexSupportService.readDocumentsIntoCache(
                documentUUIDs = zakenWithRelations.orEmpty()
                    .flatMap { it.zaakinformatieobjecten }
                    .map { it.informatieobject.extractUuid() }
                    .distinct()
                    .filterNot { it in alreadyIndexedInformatieobjectUUIDs },
                reindexCache = reindexCache
            )
        }

        val pageResults = reindexSupportService.runConcurrentPageConversions(zaakUUIDs) { zaakUUID ->
            reindexZaakTakenDocumenten(
                zaakUUID = zaakUUID,
                zaakWithRelations = zakenWithRelationsByUUID[zaakUUID],
                scope = scope,
                zaakAutorisatieGegevens = zaakAutorisatieGegevens,
                alreadyIndexedInformatieobjectUUIDs = alreadyIndexedInformatieobjectUUIDs,
                reindexCache = reindexCache
            )
        }

        val zaakOutcomes = pageResults.map { it.zaakOutcome }
        val takenOutcomes = pageResults.flatMap { it.takenOutcomes }
        val documentenOutcomes = pageResults.flatMap { it.documentenOutcomes }
        reindexSupportService.addToSolrIndex(zaakOutcomes.zoekObjecten(), performCommit = false)
        reindexSupportService.addToSolrIndex(takenOutcomes.zoekObjecten(), performCommit = false)
        reindexSupportService.addToSolrIndex(documentenOutcomes.zoekObjecten(), performCommit = false)

        val progress = (pageNumber - ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS) * Results.DEFAULT_ZGW_PAGE_SIZE + zaakUUIDs.size
        LOG.info(ReindexProgress(objectType = ZoekObjectType.ZAAK, progress = progress, totalCount = totalCount))

        return ZakenTakenDocumentenCounts(
            zaakCounts = ReindexCounts(
                successCount = zaakOutcomes.count { it is ConversionOutcome.Converted },
                skippedCount = zaakOutcomes.count { it is ConversionOutcome.Skipped }
            ),
            takenCounts = ReindexCounts(
                successCount = takenOutcomes.count { it is ConversionOutcome.Converted },
                skippedCount = takenOutcomes.count { it is ConversionOutcome.Skipped }
            ),
            documentenCounts = ReindexCounts(
                successCount = documentenOutcomes.count { it is ConversionOutcome.Converted },
                skippedCount = documentenOutcomes.count { it is ConversionOutcome.Skipped }
            )
        )
    }

    /**
     * Reindexes [zaakUUID] and, when requested, its open taken and its linked documenten, using
     * [zaakWithRelations] or else retrieving the zaak once via [ZrcClientService.readZaak], and reusing it for all
     * three conversions, including when resolving its geautoriseerde medewerkers. If retrieving or converting
     * the zaak itself fails, its taken and documenten are not attempted either for that zaak - consistent with
     * them belonging to the zaak, and avoiding retrieval calls likely to fail again for the same zaak. A listing failure
     * for the taken or documenten of an otherwise successfully indexed zaak only drops that piece for
     * this zaak (logged, not counted as a conversion error), the same way a page-listing failure is
     * handled by [ReindexSupportService.reindexAllTaken]/
     * [ReindexSupportService.reindexAllInformatieobjecten].
     */
    @Suppress("LongMethod", "LongParameterList")
    private fun reindexZaakTakenDocumenten(
        zaakUUID: UUID,
        zaakWithRelations: ZaakWithRelations?,
        scope: ReindexScope,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        alreadyIndexedInformatieobjectUUIDs: MutableSet<UUID>,
        reindexCache: ReindexCache
    ): ReindexZaakTakenDocumentenOutcome {
        val zaakConversion = try {
            reindexSupportService.runTranslatingToIndexingException {
                val zaak = zaakWithRelations?.zaak ?: zrcClientService.readZaak(zaakUUID)
                val zaakAutorisatieGegevensForZaak by lazy {
                    zaakWithRelations?.let(reindexSupportService::zaakAutorisatieGegevens)
                        ?: reindexSupportService.zaakAutorisatieGegevens(zaak)
                }
                val reusingZaak: (UUID) -> ZaakAutorisatieGegevens = {
                    if (it == zaakUUID) zaakAutorisatieGegevensForZaak else zaakAutorisatieGegevens(it)
                }
                val zaakZoekObject = zaakZoekObjectConverter.convert(
                    zaak = zaak,
                    zaakAutorisatieGegevens = reusingZaak,
                    zaakWithRelations = zaakWithRelations,
                    reindexCache = reindexCache
                )
                Triple(zaak, reusingZaak, zaakZoekObject)
            }
        } catch (indexingException: IndexingException) {
            LOG.warning(ReindexEvent.IndexingFailed(objectType = ZoekObjectType.ZAAK), indexingException)
            null
        }
        if (zaakConversion == null) {
            return ReindexZaakTakenDocumentenOutcome(ConversionOutcome.Errored, emptyList(), emptyList())
        }
        val (zaak, zaakAutorisatieGegevensReusingZaak, zaakZoekObject) = zaakConversion

        val takenOutcomes = if (scope.shouldIncludeTaken) {
            reindexSupportService.continueOnExceptions(ZoekObjectType.TAAK) {
                flowableTaskService.listOpenTasksForZaak(zaakUUID)
            }
                .orEmpty()
                .map { task ->
                    convertTaak(
                        taskId = task.id,
                        zaak = zaak,
                        zaakAutorisatieGegevens = zaakAutorisatieGegevensReusingZaak,
                        reindexCache = reindexCache
                    )
                }
        } else {
            emptyList()
        }

        val documentenOutcomes = if (scope.shouldIncludeDocumenten) {
            val zaakinformatieobjecten = zaakWithRelations?.zaakinformatieobjecten
                ?: reindexSupportService.continueOnExceptions(ZoekObjectType.DOCUMENT) {
                    zrcClientService.listZaakinformatieobjecten(zaak)
                }
            zaakinformatieobjecten
                .orEmpty()
                .mapNotNull { zaakInformatieobject ->
                    val informatieobjectUUID = zaakInformatieobject.informatieobject.extractUuid()
                    // an informatieobject can be linked to more than one zaak in ZGW; claiming the UUID
                    // here ensures it is only converted/counted once for this run, via whichever of its
                    // zaken is processed first, instead of once per zaak it is linked to
                    if (alreadyIndexedInformatieobjectUUIDs.add(informatieobjectUUID)) {
                        convertDocument(
                            zaakInformatieobject = zaakInformatieobject,
                            zaak = zaak,
                            zaakAutorisatieGegevens = zaakAutorisatieGegevensReusingZaak,
                            reindexCache = reindexCache
                        )
                    } else {
                        null
                    }
                }
        } else {
            emptyList()
        }

        return ReindexZaakTakenDocumentenOutcome(ConversionOutcome.Converted(zaakZoekObject), takenOutcomes, documentenOutcomes)
    }

    private fun convertTaak(
        taskId: String,
        zaak: Zaak,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache
    ): ConversionOutcome =
        try {
            ConversionOutcome.Converted(
                reindexSupportService.runTranslatingToIndexingException {
                    taakZoekObjectConverter.convert(
                        id = taskId,
                        zaak = zaak,
                        zaakAutorisatieGegevens = zaakAutorisatieGegevens,
                        reindexCache = reindexCache
                    )
                }
            )
        } catch (indexingException: IndexingException) {
            LOG.warning(ReindexEvent.IndexingFailed(objectType = ZoekObjectType.TAAK), indexingException)
            ConversionOutcome.Errored
        }

    private fun convertDocument(
        zaakInformatieobject: ZaakInformatieObject,
        zaak: Zaak,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache
    ): ConversionOutcome =
        try {
            ConversionOutcome.Converted(
                reindexSupportService.runTranslatingToIndexingException {
                    documentZoekObjectConverter.convert(
                        zaakInformatieobject = zaakInformatieobject,
                        zaak = zaak,
                        zaakAutorisatieGegevens = zaakAutorisatieGegevens,
                        reindexCache = reindexCache
                    )
                }
            )
        } catch (indexingException: IndexingException) {
            LOG.warning(ReindexEvent.IndexingFailed(objectType = ZoekObjectType.DOCUMENT), indexingException)
            ConversionOutcome.Errored
        }

    /**
     * Finds and accounts for documents that have no linked zaak ("orphans"), by paging through the DRC's
     * full informatieobject listing exactly as [ReindexSupportService.reindexAllInformatieobjecten] does,
     * but skipping any informatieobject UUID already reindexed via a zaak in
     * [alreadyIndexedInformatieobjectUUIDs]. Only an orphan (or a document created after the zaak-driven
     * stage already passed its zaak) reaches [DocumentZoekObjectConverter.convert] here, which still
     * returns `null` for a document with no linked zaak, counted as skipped exactly as it is today.
     */
    private fun reindexInformatieobjectenOrphanSweep(
        totalCount: Int,
        alreadyIndexedInformatieobjectUUIDs: Set<UUID>,
        reindexCache: ReindexCache
    ): ReindexCounts {
        val numberOfPages: Int = (totalCount + Results.DEFAULT_ZGW_PAGE_SIZE.toInt() - 1) /
            Results.DEFAULT_ZGW_PAGE_SIZE.toInt()
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        var counts = ReindexCounts()
        for (pageNumber in ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS..numberOfPages) {
            reindexSupportService.continueOnExceptions(ZoekObjectType.DOCUMENT) {
                reindexInformatieobjectenOrphanSweepPage(
                    pageNumber,
                    alreadyIndexedInformatieobjectUUIDs,
                    zaakAutorisatieGegevens,
                    reindexCache
                )
            }?.let { counts += it }
        }
        return counts
    }

    private fun reindexInformatieobjectenOrphanSweepPage(
        pageNumber: Int,
        alreadyIndexedInformatieobjectUUIDs: Set<UUID>,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache
    ): ReindexCounts {
        val documents = drcClientService.listEnkelvoudigInformatieObjecten(
            EnkelvoudigInformatieobjectListParameters().apply { page = pageNumber }
        ).results()
            .filterNot { it.url.extractUuid() in alreadyIndexedInformatieobjectUUIDs }
        return reindexSupportService.indexDocumentsCountingSuccesses(documents, reindexCache, zaakAutorisatieGegevens)
    }
}
