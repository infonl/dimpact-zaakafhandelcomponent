/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.EnkelvoudigInformatieobjectListParameters
import nl.info.client.zgw.drc.model.generated.EnkelvoudigInformatieObject
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.ZaakListParameters
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.zaakUUID
import nl.info.zac.authentication.systemUserContext
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.flowable.task.readZaakUUID
import nl.info.zac.log.LogEvent
import nl.info.zac.log.ZacLogger
import nl.info.zac.search.converter.DocumentZoekObjectConverter
import nl.info.zac.search.converter.TaakZoekObjectConverter
import nl.info.zac.search.converter.ZaakZoekObjectConverter
import nl.info.zac.search.converter.ZoekObjectConverter
import nl.info.zac.search.log.ReindexEvent
import nl.info.zac.search.log.ReindexProgress
import nl.info.zac.search.log.ReindexingAborted
import nl.info.zac.search.log.ReindexingFinished
import nl.info.zac.search.log.ReindexingStarted
import nl.info.zac.search.log.SolrPageFetchFailed
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.zoekobject.ZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.shared.model.SorteerRichting
import nl.info.zac.solr.SolrClientFactory
import nl.info.zac.task.model.TaakSortering
import nl.info.zac.util.AllOpen
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.readZaakAutorisatieGegevens
import org.apache.solr.client.solrj.SolrClient
import org.apache.solr.client.solrj.request.SolrQuery
import org.apache.solr.client.solrj.util.ClientUtils
import org.apache.solr.common.params.CursorMarkParams
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

internal sealed interface ConversionOutcome {
    data class Converted(val zoekObject: ZoekObject) : ConversionOutcome
    object Skipped : ConversionOutcome
    object Errored : ConversionOutcome
}

internal fun List<ConversionOutcome>.zoekObjecten(): List<ZoekObject> =
    mapNotNull { (it as? ConversionOutcome.Converted)?.zoekObject }

internal data class ReindexCounts(val successCount: Int = 0, val skippedCount: Int = 0) {
    operator fun plus(other: ReindexCounts) =
        ReindexCounts(successCount + other.successCount, skippedCount + other.skippedCount)
}

internal data class ReindexSummary(val successCount: Int, val skippedCount: Int, val totalCount: Int)

/**
 * Owns the Solr client and the generic machinery shared by every reindex path in this package: converting
 * and adding/removing Solr documents, the [ConversionOutcome]/[ReindexCounts]/[ReindexSummary] accounting
 * types, "Reindexing started/finished" message building, and the independent per-object-type reindex
 * algorithms ([reindexAllZaken]/[reindexAllInformatieobjecten]/[reindexAllTaken]).
 */
@Singleton
@AllOpen
@Suppress("TooManyFunctions")
class ReindexSupportService @Inject constructor(
    private val converterInstances: Instance<ZoekObjectConverter<out ZoekObject>>,
    private val zrcClientService: ZrcClientService,
    private val drcClientService: DrcClientService,
    private val flowableTaskService: FlowableTaskService,
    private val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,
    solrClientFactory: SolrClientFactory,
    dispatcher: CoroutineDispatcher
) {
    companion object {
        private const val SOLR_MAX_RESULTS = 100
        private const val TAKEN_MAX_RESULTS = 100
        private const val PAGE_CONVERSION_PARALLELISM = 8
        private const val ZAKEN_PAGE_PARALLELISM = 2

        private val LOG = ZacLogger.getLogger(ReindexSupportService::class)
    }

    private val pageConversionDispatcher = dispatcher.limitedParallelism(PAGE_CONVERSION_PARALLELISM)

    /**
     * Separate from [pageConversionDispatcher]: a page waits for its own conversions, so on one shared dispatcher the
     * pages could take every thread that those conversions need.
     */
    private val zakenPageDispatcher = dispatcher.limitedParallelism(ZAKEN_PAGE_PARALLELISM)

    private val solrClient: SolrClient = solrClientFactory.createSolrClient(IndexingService.SOLR_CORE)

    private val reindexStartTimes = ConcurrentHashMap<ZoekObjectType, Long>()

    fun commit() {
        runTranslatingToIndexingException {
            solrClient.commit(null, true, true)
        }
    }

    /**
     * Whether Solr answers at all, so that a failure of one object can be told apart from an outage of Solr.
     */
    fun isSolrReachable(): Boolean =
        try {
            runTranslatingToIndexingException { solrClient.ping() }
            true
        } catch (_: IndexingException) {
            false
        }

    /**
     * Makes the changes searchable without flushing them to disk, so a soft commit is much cheaper than [commit].
     * The automatic hard commit of Solr still makes them durable.
     */
    fun softCommit() {
        runTranslatingToIndexingException {
            solrClient.commit(null, true, true, true)
        }
    }

    /**
     * Builds the [ZaakListParameters] for [page] of the zaken listing, ordered consistently so that paging
     * through it in [reindexAllZaken]/[ZaakGedrevenReindexService] sees a stable ordering across pages.
     */
    internal fun zaakListParameters(page: Int) =
        ZaakListParameters().apply {
            ordering = "-identificatie"
            this.page = page
        }

    internal fun getConverter(objectType: ZoekObjectType): ZoekObjectConverter<out ZoekObject> =
        converterInstances
            .firstOrNull { it.supports(objectType) }
            ?: throw IndexingException("[$objectType] No converter found")

    private fun convert(
        converter: ZoekObjectConverter<out ZoekObject>,
        objectType: ZoekObjectType,
        objectId: String,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache?
    ): ConversionOutcome =
        toConversionOutcome(objectType) { converter.convert(objectId, zaakAutorisatieGegevens, reindexCache) }

    private fun toConversionOutcome(objectType: ZoekObjectType, convert: () -> ZoekObject?): ConversionOutcome =
        try {
            runTranslatingToIndexingException(convert)
                ?.let { ConversionOutcome.Converted(it) }
                ?: ConversionOutcome.Skipped
        } catch (indexingException: IndexingException) {
            LOG.warning(ReindexEvent.IndexingFailed(objectType = objectType), indexingException)
            ConversionOutcome.Errored
        }

    /**
     * Runs [convert] over [items] concurrently on the dedicated page-conversion dispatcher, so that callers
     * outside this class (e.g. [ZaakGedrevenReindexService]) share its concurrency limit without reaching
     * into [pageConversionDispatcher] themselves.
     */
    internal fun <T, R> runConcurrentPageConversions(items: List<T>, convert: suspend (T) -> R): List<R> =
        runBlocking(pageConversionDispatcher + systemUserContext()) {
            items.map { item -> async { convert(item) } }.awaitAll()
        }

    /**
     * Runs [reindexPage] for every page of zaken, a few pages at once, because most of the time of a page is spent on
     * waiting for the one call that reads its zaken. A page that fails is logged and left out of the result.
     */
    internal fun <T : Any> reindexZakenPages(numberOfZaken: Int, reindexPage: (Int) -> T): List<T> {
        val numberOfPages = (numberOfZaken + Results.DEFAULT_ZGW_PAGE_SIZE.toInt() - 1) / Results.DEFAULT_ZGW_PAGE_SIZE.toInt()
        return runBlocking(zakenPageDispatcher + systemUserContext()) {
            (ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS..numberOfPages)
                .map { pageNumber -> async { continueOnExceptions(ZoekObjectType.ZAAK) { reindexPage(pageNumber) } } }
                .awaitAll()
                .filterNotNull()
        }
    }

    /**
     * Reads a page of zaken with their relations in one call, or returns `null` when that fails, for example because
     * one zaak of the page has an unsupported zaakgeometrie. The caller then reads the zaken of the page one by one, so
     * that only that zaak is lost.
     */
    internal fun findZakenWithRelations(pageNumber: Int): List<ZaakWithRelations>? =
        continueOnExceptions(ZoekObjectType.ZAAK, ReindexEvent::ReindexingWithoutRelations) {
            zrcClientService.listZakenWithRelations(zaakListParameters(pageNumber)).results()
        }

    /**
     * Converts [objectIds] concurrently, sharing one
     * [zaakAutorisatieGegevens] lookup across all of them by default, memoized per zaak UUID via
     * [memoizedZaakAutorisatieGegevens] so that objects linked to the same zaak (e.g. several
     * documents of one zaak within a reindex page) share one ZGW call instead of each deriving the flag
     * on its own.
     */
    internal fun convertObjects(
        objectIds: List<String>,
        objectType: ZoekObjectType,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens = memoizedZaakAutorisatieGegevens(),
        reindexCache: ReindexCache? = null
    ): List<ConversionOutcome> =
        getConverter(objectType).let { converter ->
            runConcurrentPageConversions(objectIds) { objectId ->
                convert(converter, objectType, objectId, zaakAutorisatieGegevens, reindexCache)
            }
        }

    /**
     * Converts and indexes documents that the caller already read, for example because listing them returns them
     * completely.
     */
    internal fun indexDocumentsCountingSuccesses(
        documents: List<EnkelvoudigInformatieObject>,
        reindexCache: ReindexCache,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ): ReindexCounts {
        val converter = getConverter(ZoekObjectType.DOCUMENT) as DocumentZoekObjectConverter
        val documentsWithLinks = runConcurrentPageConversions(documents) { document ->
            document to continueOnExceptions(ZoekObjectType.DOCUMENT) { zrcClientService.listZaakinformatieobjecten(document) }
        }
        val zaakAutorisatieGegevensOfPage = readZakenOfPage(
            zaakUUIDs = documentsWithLinks.mapNotNull { (_, links) -> links?.firstOrNull()?.zaakUUID },
            objectType = ZoekObjectType.DOCUMENT,
            reindexCache = reindexCache,
            zaakAutorisatieGegevens = zaakAutorisatieGegevens
        )
        return runConcurrentPageConversions(documentsWithLinks) { (document, links) ->
            if (links == null) {
                ConversionOutcome.Errored
            } else {
                toConversionOutcome(ZoekObjectType.DOCUMENT) {
                    links.firstOrNull()?.let { zaakInformatieobject ->
                        converter.convert(
                            document = document,
                            zaakInformatieobject = zaakInformatieobject,
                            zaakAutorisatieGegevens = zaakAutorisatieGegevensOfPage,
                            reindexCache = reindexCache
                        )
                    }
                }
            }
        }.let(::indexCountingSuccesses)
    }

    /**
     * Reads the zaken of one page with their eigenschappen in one call, for the conversions of that page. A zaak that is
     * not in the result, or every zaak when the call fails, is read on its own by the conversion that needs it.
     *
     * @return the lookup for the zaak-level data, which uses [zaakAutorisatieGegevens] for a zaak that is not in the result
     */
    private fun readZakenOfPage(
        zaakUUIDs: List<UUID>,
        objectType: ZoekObjectType,
        reindexCache: ReindexCache,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ): (UUID) -> ZaakAutorisatieGegevens {
        if (zaakUUIDs.isEmpty()) return zaakAutorisatieGegevens
        val zaken = continueOnExceptions(objectType, ReindexEvent::ReindexingWithoutBatch) {
            zrcClientService.searchZakenWithEigenschappen(zaakUUIDs.distinct())
        }.orEmpty()
        zaken.forEach { reindexCache.putZaak(it.zaak) }
        val zaakAutorisatieGegevensByZaakUUID = zaken.associate {
            it.zaak.uuid to zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(
                zaak = it.zaak,
                zaakeigenschappen = it.zaakeigenschappen
            )
        }
        return { zaakUUID -> zaakAutorisatieGegevensByZaakUUID[zaakUUID] ?: zaakAutorisatieGegevens(zaakUUID) }
    }

    /**
     * Reads the documents in as few calls as possible into [reindexCache]. A document that is not in the result is read on
     * its own by the conversion that needs it.
     */
    internal fun readDocumentsIntoCache(documentUUIDs: List<UUID>, reindexCache: ReindexCache) =
        documentUUIDs.chunked(Results.DEFAULT_ZGW_PAGE_SIZE.toInt()).forEach { chunk ->
            continueOnExceptions(ZoekObjectType.DOCUMENT, ReindexEvent::ReindexingWithoutBatch) {
                drcClientService.searchEnkelvoudigInformatieObjecten(chunk).forEach(reindexCache::putDocument)
            }
        }

    private fun indexCountingSuccesses(outcomes: List<ConversionOutcome>): ReindexCounts {
        addToSolrIndex(outcomes.zoekObjecten(), performCommit = false)
        return ReindexCounts(
            successCount = outcomes.count { it is ConversionOutcome.Converted },
            skippedCount = outcomes.count { it is ConversionOutcome.Skipped }
        )
    }

    /**
     * Best-effort: this count is purely informational, so a Solr hiccup here must not abort
     * reindexing itself (nor, via [continueOnExceptions], the remaining object types in
     * `IndexingService.reindexAll`).
     */
    private fun countInSolrIndex(objectType: ZoekObjectType): Long? =
        continueOnExceptions(objectType, ReindexEvent::SolrDocumentCountFailed) {
            solrClient.query(
                SolrQuery("*:*").apply {
                    addFilterQuery("type:$objectType")
                    rows = 0
                }
            ).results.numFound
        }

    /**
     * Builds the "Reindexing started" log message for [objectType], including the current Solr
     * document count for that type (i.e. before any entities are removed or reindexed), and keeps the start
     * time, so that the finished or aborted message has the duration of the reindex.
     */
    internal fun reindexStarted(objectType: ZoekObjectType): ReindexingStarted {
        reindexStartTimes[objectType] = System.nanoTime()
        return ReindexingStarted(objectType = objectType, solrDocumentCount = countInSolrIndex(objectType))
    }

    private fun reindexDurationMs(objectType: ZoekObjectType): Long? =
        reindexStartTimes.remove(objectType)?.let { TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - it) }

    /**
     * Deletes the existing Solr documents of [objectType]. Only called once the total count for
     * that type is known, so that an early abort (e.g. the count could not be determined) never
     * deletes entities that reindexing will not get a chance to replace.
     */
    internal fun deleteExistingEntities(objectType: ZoekObjectType) {
        LOG.info(ReindexEvent.ExistingDocumentsDeletionStarted(objectType = objectType))
        removeEntitiesFromSolrIndex(objectType)
    }

    /**
     * Builds the "Reindexing finished" (or, when [summary] is `null`, "Reindexing aborted") log message
     * for [objectType], including the reindexed/skipped/error totals from [summary] when reindexing was
     * actually attempted, and the current Solr document count for that type (i.e. after reindexing has
     * completed, or was aborted). Skipped objects (the converter legitimately decided not to index them)
     * are reported separately from errors, so an "errors" count only ever reflects an actual per-object
     * failure - with one caveat: [ReindexSummary.totalCount] is the ZGW API's total count captured once
     * before paging starts, while successCount/skippedCount accumulate as paging proceeds afterwards.
     * Objects created or deleted in the ZGW API while a reindex is running can therefore surface as a
     * phantom error count here (or mask a real one), purely from that drift, not from a conversion
     * failure. Since paging can overshoot the snapshot (e.g. more objects created after the page count
     * was fixed), the raw difference can go negative, so it is clamped to zero rather than logged as-is.
     */
    private fun reindexFinished(objectType: ZoekObjectType, summary: ReindexSummary?): LogEvent =
        summary?.let { (successCount, skippedCount, totalCount) ->
            ReindexingFinished(
                objectType = objectType,
                reindexedCount = successCount,
                totalCount = totalCount,
                skippedCount = skippedCount,
                errorCount = (totalCount - successCount - skippedCount).coerceAtLeast(0),
                solrDocumentCount = countInSolrIndex(objectType),
                durationMs = reindexDurationMs(objectType)
            )
        } ?: ReindexingAborted(
            objectType = objectType,
            solrDocumentCount = countInSolrIndex(objectType),
            durationMs = reindexDurationMs(objectType)
        )

    /**
     * Commits (when [summary] is non-null) and logs the "Reindexing finished" message for [objectType].
     * Shared by `IndexingService.reindexReserved` (a single independently reindexed object type) and
     * [ZaakGedrevenReindexService] (each object type covered by the zaak-driven combined pass), so both
     * report completion identically.
     *
     * @return `true` if the reindex of [objectType] finished, `false` if it was aborted
     */
    internal fun finishReindex(objectType: ZoekObjectType, summary: ReindexSummary?): Boolean {
        // only commit when reindexing was actually attempted: existing entities are only
        // deleted once the total count is known (see e.g. reindexAllZaken), so a null summary
        // means nothing was deleted either, and there is nothing to make visible
        if (summary != null) {
            // ensure the removed/reindexed entities are visible to the searcher before reporting
            // the finished Solr document count, since bulk (re)indexing never commits per page.
            // Best-effort: a commit failure here must not discard the reindexing work already
            // done, nor abort the remaining object types in reindexAll() - the new/removed
            // entities simply become visible whenever Solr's own autoCommit next fires instead.
            continueOnExceptions(objectType) { commit() }
        }
        LOG.info(reindexFinished(objectType, summary))
        return summary != null
    }

    internal fun addToSolrIndex(zoekObjecten: List<ZoekObject?>, performCommit: Boolean) {
        val beansToBeAdded = zoekObjecten.filterNotNull()
        if (beansToBeAdded.isEmpty()) {
            return
        }
        runTranslatingToIndexingException {
            solrClient.addBeans(beansToBeAdded)
            if (performCommit) {
                commit()
            }
        }
    }

    private fun removeFromSolrIndex(idsToBeDeleted: List<String>) {
        if (idsToBeDeleted.isEmpty()) {
            return
        }
        runTranslatingToIndexingException {
            solrClient.deleteById(idsToBeDeleted)
        }
    }

    internal fun listDocumentIdsIndexedForZaak(zaakUUID: UUID): List<String> {
        val query = SolrQuery("*:*").apply {
            setFields("id")
            addFilterQuery("type:${ZoekObjectType.DOCUMENT}")
            addFilterQuery("informatieobject_zaakUuid:${ClientUtils.escapeQueryChars(zaakUUID.toString())}")
            addSort("id", SolrQuery.ORDER.asc)
            rows = SOLR_MAX_RESULTS
        }
        val documentIds = mutableListOf<String>()
        var cursorMark = CursorMarkParams.CURSOR_MARK_START
        while (true) {
            query.set(CursorMarkParams.CURSOR_MARK_PARAM, cursorMark)
            val response = runTranslatingToIndexingException { solrClient.query(query) }
            response.results.mapTo(documentIds) { it.getFieldValue("id").toString() }
            if (cursorMark == response.nextCursorMark) return documentIds
            cursorMark = response.nextCursorMark
        }
    }

    internal fun removeFromSolrIndex(id: String) {
        runTranslatingToIndexingException {
            solrClient.deleteById(id)
        }
    }

    private fun removeEntitiesFromSolrIndex(objectType: ZoekObjectType) {
        val query = SolrQuery("*:*").apply {
            setFields("id")
            addFilterQuery("type:$objectType")
            addSort("id", SolrQuery.ORDER.asc)
            rows = SOLR_MAX_RESULTS
        }
        var cursorMark = CursorMarkParams.CURSOR_MARK_START
        while (true) {
            query.set(CursorMarkParams.CURSOR_MARK_PARAM, cursorMark)
            val response = continueOnExceptions(objectType) { solrClient.query(query) }
            if (response == null) {
                LOG.warning(SolrPageFetchFailed(objectType = objectType, cursorMark = cursorMark))
                return
            }

            continueOnExceptions(objectType) {
                removeFromSolrIndex(response.results.mapNotNull { it["id"].toString() })
            }
            if (cursorMark == response.nextCursorMark) {
                break
            }
            cursorMark = response.nextCursorMark
        }
    }

    /**
     * Returns a [ZaakAutorisatieGegevens] lookup that memoizes the underlying zaakregister calls per zaak
     * UUID, so that converting several zoekobjecten linked to the same zaak shares one call. Backed by a
     * [ConcurrentHashMap] so that it is also safe to share across [convertObjects]' concurrent page
     * conversions, not just sequential callers.
     */
    internal fun memoizedZaakAutorisatieGegevens(): (UUID) -> ZaakAutorisatieGegevens {
        val zaakAutorisatieGegevensByZaakUUID = ConcurrentHashMap<UUID, ZaakAutorisatieGegevens>()
        return { zaakUUID ->
            zaakAutorisatieGegevensByZaakUUID.computeIfAbsent(zaakUUID) { zaakAutorisatieGegevens(zaakUUID) }
        }
    }

    internal fun zaakAutorisatieGegevens(zaak: Zaak) =
        zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(zrcClientService, zaak)

    internal fun zaakAutorisatieGegevens(zaakWithRelations: ZaakWithRelations) =
        zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(
            zaak = zaakWithRelations.zaak,
            zaakeigenschappen = zaakWithRelations.zaakeigenschappen,
            rollen = zaakWithRelations.rollen
        )

    internal fun zaakAutorisatieGegevens(zaakUUID: UUID) =
        zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(zrcClientService, zaakUUID)

    internal fun reindexAllZaken(): ReindexSummary? {
        val numberOfZaken = continueOnExceptions(ZoekObjectType.ZAAK) {
            zrcClientService.listZakenUuids(zaakListParameters(ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS)).count()
        }
        if (numberOfZaken == null) {
            LOG.warning(ReindexEvent.ReindexCountNotFound(objectType = ZoekObjectType.ZAAK))
            return null
        }
        deleteExistingEntities(ZoekObjectType.ZAAK)

        val reindexCache = ReindexCache()
        val counts = reindexZakenPages(numberOfZaken) { reindexZakenPage(it, numberOfZaken, reindexCache) }
            .fold(ReindexCounts(), ReindexCounts::plus)
        return ReindexSummary(counts.successCount, counts.skippedCount, numberOfZaken)
    }

    private fun reindexZakenPage(pageNumber: Int, totalCount: Int, reindexCache: ReindexCache): ReindexCounts {
        val zakenWithRelations = findZakenWithRelations(pageNumber)
        val outcomes = if (zakenWithRelations == null) {
            val ids = zrcClientService.listZakenUuids(zaakListParameters(pageNumber)).results().map { it.uuid.toString() }
            convertObjects(objectIds = ids, objectType = ZoekObjectType.ZAAK, reindexCache = reindexCache)
        } else {
            convertZakenWithRelations(zakenWithRelations, reindexCache)
        }
        val counts = indexCountingSuccesses(outcomes)
        val progress = (pageNumber - ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS) * Results.DEFAULT_ZGW_PAGE_SIZE + outcomes.size
        LOG.info(ReindexProgress(objectType = ZoekObjectType.ZAAK, progress = progress, totalCount = totalCount))
        return counts
    }

    private fun convertZakenWithRelations(
        zakenWithRelations: List<ZaakWithRelations>,
        reindexCache: ReindexCache
    ): List<ConversionOutcome> {
        val converter = getConverter(ZoekObjectType.ZAAK) as ZaakZoekObjectConverter
        return runConcurrentPageConversions(zakenWithRelations) { zaakWithRelations ->
            toConversionOutcome(ZoekObjectType.ZAAK) {
                converter.convert(
                    zaak = zaakWithRelations.zaak,
                    zaakAutorisatieGegevens = { zaakAutorisatieGegevens(zaakWithRelations) },
                    zaakWithRelations = zaakWithRelations,
                    reindexCache = reindexCache
                )
            }
        }
    }

    /**
     * Reindexes every informatieobject, sharing one memoized `zaakAutorisatieGegevens` lookup across
     * every page of the reindex, instead of each document's conversion deriving the flag on its own — this
     * reindex can cover every informatieobject in the environment, so several documents linked to the same
     * zaak sharing one ZGW call matters here far more than within a single page.
     */
    internal fun reindexAllInformatieobjecten(): ReindexSummary? {
        val numberOfInformatieobjecten = continueOnExceptions(ZoekObjectType.DOCUMENT) {
            drcClientService.listEnkelvoudigInformatieObjecten(
                EnkelvoudigInformatieobjectListParameters().apply {
                    page = ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS
                }
            ).count()
        }
        if (numberOfInformatieobjecten == null) {
            LOG.warning(ReindexEvent.ReindexCountNotFound(objectType = ZoekObjectType.DOCUMENT))
            return null
        }
        deleteExistingEntities(ZoekObjectType.DOCUMENT)

        val numberOfPages: Int = (numberOfInformatieobjecten + Results.DEFAULT_ZGW_PAGE_SIZE.toInt() - 1) /
            Results.DEFAULT_ZGW_PAGE_SIZE.toInt()

        val reindexCache = ReindexCache()
        val zaakAutorisatieGegevens = memoizedZaakAutorisatieGegevens()
        var counts = ReindexCounts()
        for (pageNumber in ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS..numberOfPages) {
            continueOnExceptions(ZoekObjectType.DOCUMENT) {
                reindexInformatieobjectenPage(
                    pageNumber = pageNumber,
                    totalCount = numberOfInformatieobjecten,
                    reindexCache = reindexCache,
                    zaakAutorisatieGegevens = zaakAutorisatieGegevens
                )
            }?.let { counts += it }
        }
        return ReindexSummary(counts.successCount, counts.skippedCount, numberOfInformatieobjecten)
    }

    private fun reindexInformatieobjectenPage(
        pageNumber: Int,
        totalCount: Int,
        reindexCache: ReindexCache,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ): ReindexCounts {
        val documents = drcClientService.listEnkelvoudigInformatieObjecten(
            EnkelvoudigInformatieobjectListParameters().apply { page = pageNumber }
        ).results()
        val counts = indexDocumentsCountingSuccesses(documents, reindexCache, zaakAutorisatieGegevens)
        val progress = (pageNumber - ZgwApiService.FIRST_PAGE_NUMBER_ZGW_APIS) * Results.DEFAULT_ZGW_PAGE_SIZE + documents.size
        LOG.info(ReindexProgress(objectType = ZoekObjectType.DOCUMENT, progress = progress, totalCount = totalCount))
        return counts
    }

    /**
     * Reindexes every open taak, sharing one memoized `zaakAutorisatieGegevens` lookup across every
     * page of the reindex, instead of each taak's conversion deriving the flag on its own — several open
     * taken of the same zaak landing in different pages still share one ZGW call this way.
     */
    internal fun reindexAllTaken(): ReindexSummary? {
        val numberOfTasks = continueOnExceptions(ZoekObjectType.TAAK) { flowableTaskService.countOpenTasks() }
        if (numberOfTasks == null) {
            LOG.warning(ReindexEvent.ReindexCountNotFound(objectType = ZoekObjectType.TAAK))
            return null
        }
        deleteExistingEntities(ZoekObjectType.TAAK)

        val numberOfPages: Int = (numberOfTasks.toInt() + TAKEN_MAX_RESULTS - 1) / TAKEN_MAX_RESULTS

        val reindexCache = ReindexCache()
        val zaakAutorisatieGegevens = memoizedZaakAutorisatieGegevens()
        var counts = ReindexCounts()
        for (pageNumber in 0 until numberOfPages) {
            continueOnExceptions(ZoekObjectType.TAAK) {
                reindexTakenPage(
                    pageNumber = pageNumber,
                    totalCount = numberOfTasks.toInt(),
                    reindexCache = reindexCache,
                    zaakAutorisatieGegevens = zaakAutorisatieGegevens
                )
            }?.let { counts += it }
        }
        return ReindexSummary(counts.successCount, counts.skippedCount, numberOfTasks.toInt())
    }

    private fun reindexTakenPage(
        pageNumber: Int,
        totalCount: Int,
        reindexCache: ReindexCache,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ): ReindexCounts {
        val firstResult = pageNumber * TAKEN_MAX_RESULTS
        val tasks = flowableTaskService.listOpenTasks(
            taakSortering = TaakSortering.CREATIEDATUM,
            sorteerRichting = SorteerRichting.DESCENDING,
            firstResult = firstResult,
            maxResults = TAKEN_MAX_RESULTS
        )
        if (tasks.isEmpty()) {
            return ReindexCounts()
        }
        val counts = indexTakenCountingSuccesses(tasks.map { it.id }, reindexCache, zaakAutorisatieGegevens)
        val progress = firstResult + tasks.size
        LOG.info(ReindexProgress(objectType = ZoekObjectType.TAAK, progress = progress.toLong(), totalCount = totalCount))
        return counts
    }

    private fun indexTakenCountingSuccesses(
        taskIds: List<String>,
        reindexCache: ReindexCache,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ): ReindexCounts {
        val converter = getConverter(ZoekObjectType.TAAK) as TaakZoekObjectConverter
        val tasksWithZaakUUIDs = runConcurrentPageConversions(taskIds) { taskId ->
            continueOnExceptions(ZoekObjectType.TAAK) { flowableTaskService.readTask(taskId).let { it to readZaakUUID(it) } }
        }
        val zaakAutorisatieGegevensOfPage = readZakenOfPage(
            zaakUUIDs = tasksWithZaakUUIDs.mapNotNull { it?.second },
            objectType = ZoekObjectType.TAAK,
            reindexCache = reindexCache,
            zaakAutorisatieGegevens = zaakAutorisatieGegevens
        )
        return runConcurrentPageConversions(tasksWithZaakUUIDs) { taskWithZaakUUID ->
            taskWithZaakUUID?.let { (taskInfo, _) ->
                toConversionOutcome(ZoekObjectType.TAAK) {
                    converter.convert(taskInfo, zaakAutorisatieGegevensOfPage, reindexCache)
                }
            } ?: ConversionOutcome.Errored
        }.let(::indexCountingSuccesses)
    }

    @Suppress("TooGenericExceptionCaught")
    internal fun <T> runTranslatingToIndexingException(fn: () -> T): T {
        try {
            return fn()
        } catch (indexingException: IndexingException) {
            throw indexingException
        } catch (exception: Exception) {
            throw IndexingException(IndexingService.SOLR_INDEXING_ERROR_MESSAGE, exception)
        }
    }

    internal fun <T> continueOnExceptions(
        objectType: ZoekObjectType,
        failureEvent: (ZoekObjectType) -> LogEvent = ReindexEvent::IndexingFailed,
        fn: () -> T
    ): T? =
        try {
            runTranslatingToIndexingException { fn() }
        } catch (indexingException: IndexingException) {
            LOG.warning(failureEvent(objectType), indexingException)
            null
        }
}
