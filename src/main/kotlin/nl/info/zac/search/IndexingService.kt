/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import jakarta.annotation.PreDestroy
import jakarta.inject.Inject
import jakarta.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.zac.authentication.runAsSystemUser
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.flowable.util.isOpen
import nl.info.zac.log.Outcome
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger
import nl.info.zac.search.converter.DocumentZoekObjectConverter
import nl.info.zac.search.converter.TaakZoekObjectConverter
import nl.info.zac.search.converter.ZaakZoekObjectConverter
import nl.info.zac.search.log.CompleteReindexingFinished
import nl.info.zac.search.log.CompleteReindexingStarted
import nl.info.zac.search.log.ReindexEvent
import nl.info.zac.search.log.ReindexingFailed
import nl.info.zac.search.log.ReindexingFailedUnexpectedly
import nl.info.zac.search.log.SearchIndexRetryFailed
import nl.info.zac.search.log.SearchIndexRetryRoundFailed
import nl.info.zac.search.log.UnreadableDocumentRemovedFromIndex
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.zoekobject.DocumentZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.util.AllOpen
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.logging.Level

/**
 * Public entry point for indexing/reindexing ZAC's Solr search index. The generic Solr/conversion
 * machinery and the independent per-object-type reindex algorithms live in [ReindexSupportService]; the
 * `ZAAK`+`TAAK`+`DOCUMENT` combined zaak-driven reindex pass lives in [ZaakGedrevenReindexService]. This
 * class owns the public API surface, the reindex reservation bookkeeping ([reindexingViewfinder]), and the
 * background-launch coroutine machinery, delegating the actual indexing work to those two collaborators.
 */
@Singleton
@AllOpen
@Suppress("TooManyFunctions")
class IndexingService @Inject constructor(
    private val reindexSupportService: ReindexSupportService,
    private val zaakGedrevenReindexService: ZaakGedrevenReindexService,
    private val zrcClientService: ZrcClientService,
    private val flowableTaskService: FlowableTaskService,
    private val documentZoekObjectConverter: DocumentZoekObjectConverter,
    private val zaakZoekObjectConverter: ZaakZoekObjectConverter,
    private val taakZoekObjectConverter: TaakZoekObjectConverter,
    private val searchIndexChangeNotifier: SearchIndexChangeNotifier,
    private val searchIndexRetries: SearchIndexRetries,

    /**
     * Declare a Kotlin coroutine dispatcher here so that it can be overridden in unit tests with a test dispatcher
     * while in normal operation it will be injected using [nl.info.zac.util.CoroutineDispatcherProducer].
     */
    dispatcher: CoroutineDispatcher
) {
    companion object {
        const val SOLR_CORE = "zac"
        const val SOLR_INDEXING_ERROR_MESSAGE = "Error occurred during Solr indexing"

        private val LOG = ZacLogger.getLogger(IndexingService::class)
        private val reindexingViewfinder = ConcurrentHashMap.newKeySet<ZoekObjectType>()
        private const val MAX_CONSECUTIVE_RETRY_FAILURES = 3
    }

    /**
     * Owns every background reindex launched via [reindexAsync]/[reindexAllAsync], so that they can be
     * cancelled together on [shutdown] instead of leaking daemon coroutines (and the deployment classloader
     * they pin) past application undeploy. [exceptionHandler] is the single backstop that logs any failure
     * that escapes a launched reindex since a fire-and-forget coroutine has no caller to propagate to.
     */
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        LOG.severe(ReindexingFailedUnexpectedly, throwable)
    }
    private val coroutineScope = CoroutineScope(SupervisorJob() + dispatcher + exceptionHandler)

    /**
     * For a launch that runs as a unit of work, whose record already has the failure, so that it is not logged twice.
     */
    private val unitOfWorkExceptionHandler = CoroutineExceptionHandler { _, _ -> }

    @PreDestroy
    fun shutdown() {
        coroutineScope.cancel()
    }

    /**
     * Adds objectId to the Solr index and optionally performs a (hard) Solr commit so
     * that the Solr index is updated immediately.
     * Beware that hard Solr commits are relatively expensive operations.
     *
     * @param objectId      the object id to be indexed
     * @param objectType    the object type
     * @param performCommit whether to perform a hard Solr commit
     */
    fun indexeerDirect(objectId: String, objectType: ZoekObjectType, performCommit: Boolean) {
        val converter = reindexSupportService.getConverter(objectType)
        val zoekObject = reindexSupportService.continueOnExceptions(objectType) {
            retryLaterOnFailure(objectType, objectId) { converter.convert(objectId) }
        }
        retryLaterOnFailure(objectType, objectId) { addToSolrIndexAndNotify(listOf(zoekObject), performCommit) }
    }

    /**
     * Add a list of objectIds to the Solr index and optionally performs a (hard) Solr commit so
     * that the Solr index is updated immediately.
     * Beware that hard Solr commits are relatively expensive operations.
     *
     * @param objectIds     the list of object ids to be indexed
     * @param objectType    the object type
     * @param performCommit whether to perform a hard Solr commit
     */
    fun indexeerDirect(objectIds: List<String>, objectType: ZoekObjectType, performCommit: Boolean) {
        val zoekObjecten = reindexSupportService.convertObjects(objectIds, objectType).zoekObjecten()
        try {
            addToSolrIndexAndNotify(zoekObjecten, performCommit)
        } catch (indexingException: IndexingException) {
            objectIds.forEach { searchIndexRetries.indexingFailed(objectType, it) }
            throw indexingException
        }
    }

    /**
     * Indexes the objects whose indexing failed before again, every [retryInterval], on [coroutineScope], until
     * [shutdown].
     */
    fun retryFailedIndexingEvery(retryInterval: Duration) {
        coroutineScope.launch {
            while (isActive) {
                delay(retryInterval.toMillis())
                ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) { retryFailedIndexingRound() }
            }
        }
    }

    /**
     * An exception that escapes a round would end all later rounds.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun retryFailedIndexingRound() {
        try {
            runAsSystemUser { retryFailedIndexing() }
        } catch (runtimeException: RuntimeException) {
            ZacLogger.currentUnitOfWork()?.caughtFailure = runtimeException
            LOG.warning(SearchIndexRetryRoundFailed, runtimeException)
        }
    }

    /**
     * Indexes the objects whose indexing failed before again. After a few failures in a row the round asks Solr
     * whether it answers at all, and stops when it does not, so that an outage of Solr costs a few attempts per round
     * and not one per object, while an object that fails on its own does not hold up the others. The objects of one
     * zaak share one lookup of the zaak data.
     */
    fun retryFailedIndexing() {
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        var consecutiveFailures = 0
        for ((key, retry) in searchIndexRetries.pending()) {
            if (consecutiveFailures >= MAX_CONSECUTIVE_RETRY_FAILURES) {
                if (!reindexSupportService.isSolrReachable()) return
                consecutiveFailures = 0
            }
            try {
                reindexSupportService.runTranslatingToIndexingException {
                    retryIndexing(key, retry, zaakAutorisatieGegevens)
                }
                searchIndexRetries.retrySucceeded(key, retry)
                consecutiveFailures = 0
            } catch (indexingException: IndexingException) {
                LOG.fine(SearchIndexRetryFailed(zoekObjectType = key.objectType), indexingException)
                searchIndexRetries.retryFailed(key, retry)
                consecutiveFailures++
            }
        }
    }

    /**
     * Retries a removal of a document as a refresh of it, because the document may be linked to a zaak again since the
     * removal failed: it is only removed when it no longer exists or is no longer linked to a zaak.
     */
    private fun retryIndexing(
        key: SearchIndexRetries.Key,
        retry: SearchIndexRetries.Retry,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ) {
        val zoekObject = when {
            !retry.isRemoval ->
                reindexSupportService.getConverter(key.objectType).convert(key.objectId, zaakAutorisatieGegevens)
            key.objectType == ZoekObjectType.DOCUMENT ->
                convertDocumentForRemovalRetry(key.objectId, retry, zaakAutorisatieGegevens)
            else -> null
        }
        if (zoekObject == null && retry.isRemoval) {
            reindexSupportService.removeFromSolrIndex(key.objectId)
            searchIndexChangeNotifier.removed(key.objectType)
        } else {
            addToSolrIndexAndNotify(listOf(zoekObject), performCommit = false)
        }
    }

    /**
     * On the last attempt a document that cannot be read from the Documenten or Zaken API is removed anyway, so that a
     * deleted or detached document does not stay searchable when those APIs keep failing.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun convertDocumentForRemovalRetry(
        documentId: String,
        retry: SearchIndexRetries.Retry,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ): DocumentZoekObject? =
        try {
            documentZoekObjectConverter.convertUnlessDeleted(documentId, zaakAutorisatieGegevens)
        } catch (runtimeException: RuntimeException) {
            if (!searchIndexRetries.isLastAttempt(retry)) throw runtimeException
            LOG.warning(UnreadableDocumentRemovedFromIndex, runtimeException)
            null
        }

    private fun <T> retryLaterOnFailure(objectType: ZoekObjectType, objectId: String, fn: () -> T): T =
        try {
            reindexSupportService.runTranslatingToIndexingException(fn)
        } catch (indexingException: IndexingException) {
            searchIndexRetries.indexingFailed(objectType, objectId)
            throw indexingException
        }

    /**
     * Launches [reindexAll] in the background on [coroutineScope] and returns immediately. Any
     * failure that escapes [reindexAll] itself (it already catches per object type) is logged by
     * [exceptionHandler], the same backstop used by [reindexAsync].
     *
     * @param objectTypes the object types to reindex; defaults to all object types
     */
    fun reindexAllAsync(objectTypes: Set<ZoekObjectType> = ZoekObjectType.entries.toSet()) {
        coroutineScope.launch {
            reindexAll(objectTypes)
        }
    }

    /**
     * Reindexes all object types (`ZAAK`, `TAAK`, `DOCUMENT`) as a single, complete reindexing
     * process: logs when the complete process starts and finishes, in addition to the existing
     * per-object-type logging (including Solr document counts) performed by [reindex].
     *
     * When [objectTypes] includes `ZAAK` together with `TAAK` and/or `DOCUMENT`, those are reindexed
     * through [reindexCombined], which retrieves each zaak from ZGW at most once and reuses it for that
     * zaak's own reindex as well as its taken and documenten, instead of each taak/document independently
     * retrieving the same zaak again. Any object type not covered by that combination (e.g. `TAAK` or
     * `DOCUMENT` requested without `ZAAK`) still goes through the independent [reindex] path.
     *
     * @param objectTypes the object types to reindex; defaults to all object types
     */
    @Suppress("TooGenericExceptionCaught")
    fun reindexAll(objectTypes: Set<ZoekObjectType> = ZoekObjectType.entries.toSet()) {
        val orderedObjectTypes = objectTypes.sorted()
        val startTime = System.nanoTime()
        LOG.info(CompleteReindexingStarted(objectTypes = orderedObjectTypes))
        val combinedObjectTypes = combinableObjectTypes(objectTypes)
        val isCombinedReindexSuccessful = combinedObjectTypes.isEmpty() || reindexCombinedOrLogFailure(combinedObjectTypes)
        val isEveryOtherReindexSuccessful = orderedObjectTypes
            .filterNot { it in combinedObjectTypes }
            .map(::reindexOrLogFailure)
            .all { it }
        val isSuccessful = isCombinedReindexSuccessful && isEveryOtherReindexSuccessful
        LOG.log(
            if (isSuccessful) Level.INFO else Level.WARNING,
            CompleteReindexingFinished(
                objectTypes = orderedObjectTypes,
                outcome = if (isSuccessful) Outcome.SUCCESS else Outcome.FAILURE,
                durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime)
            )
        )
    }

    @Suppress("TooGenericExceptionCaught")
    private fun reindexCombinedOrLogFailure(objectTypes: Set<ZoekObjectType>): Boolean =
        try {
            reindexCombined(objectTypes)
        } catch (exception: Exception) {
            LOG.severe(ReindexingFailed(objectTypes = objectTypes), exception)
            false
        }

    /**
     * The subset of [objectTypes] that [reindexCombined] can reindex together: `ZAAK` together with
     * `TAAK` and/or `DOCUMENT`. Returns an empty set when `ZAAK` is not requested together with at least
     * one of the other two, since there is then no zaak-pass retrieval for `TAAK`/`DOCUMENT` to reuse.
     */
    private fun combinableObjectTypes(objectTypes: Set<ZoekObjectType>): Set<ZoekObjectType> =
        if (ZoekObjectType.ZAAK in objectTypes &&
            (ZoekObjectType.TAAK in objectTypes || ZoekObjectType.DOCUMENT in objectTypes)
        ) {
            objectTypes.intersect(setOf(ZoekObjectType.ZAAK, ZoekObjectType.TAAK, ZoekObjectType.DOCUMENT))
        } else {
            emptySet()
        }

    /**
     * Runs [reindex] for [objectType], logging (rather than propagating) any failure that escapes it, so
     * that [reindexAll] continues with the remaining object types regardless.
     *
     * @return `false` if the reindex failed or was aborted, `true` otherwise
     */
    @Suppress("TooGenericExceptionCaught")
    private fun reindexOrLogFailure(objectType: ZoekObjectType): Boolean =
        try {
            reindex(objectType)
        } catch (exception: Exception) {
            // catches more than IndexingException on purpose
            // an unguarded exception anywhere in reindex() must not abort the reindexing process
            LOG.severe(ReindexingFailed(objectTypes = listOf(objectType)), exception)
            false
        }

    /**
     * Reindexes [objectTypes] (`ZAAK` together with `TAAK` and/or `DOCUMENT`) as one zaak-driven combined
     * pass via [ZaakGedrevenReindexService.reindex], reserving all of [objectTypes] in
     * [reindexingViewfinder] together so that a standalone trigger for any of them is rejected as "still
     * in progress" for the duration of the combined pass, consistent with [reindex]'s own single-type
     * reservation. If any of [objectTypes] is already in progress, none are reserved here; each is instead
     * reindexed independently via [reindexOrLogFailure], so the free ones still reindex and the busy one
     * logs "still in progress" exactly as [reindex] does on its own.
     *
     * @return `false` if the reindex of any of [objectTypes] failed or was aborted, `true` otherwise
     */
    private fun reindexCombined(objectTypes: Set<ZoekObjectType>): Boolean {
        val reserved = mutableSetOf<ZoekObjectType>()
        val areAllReserved = objectTypes.all { objectType ->
            reindexingViewfinder.add(objectType).also { added -> if (added) reserved += objectType }
        }
        if (!areAllReserved) {
            reserved.forEach(reindexingViewfinder::remove)
            return objectTypes.sorted().map(::reindexOrLogFailure).all { it }
        }
        return try {
            runAsSystemUser {
                zaakGedrevenReindexService.reindex(
                    ReindexScope(
                        shouldIncludeTaken = ZoekObjectType.TAAK in objectTypes,
                        shouldIncludeDocumenten = ZoekObjectType.DOCUMENT in objectTypes
                    )
                )
            }
        } finally {
            reserved.forEach(reindexingViewfinder::remove)
            objectTypes.forEach(searchIndexChangeNotifier::reindexed)
        }
    }

    /**
     * Launches [objectType]'s reindex in the background on [coroutineScope] and returns immediately,
     * unless it is already in progress, in which case nothing is launched.
     *
     * @return `true` if reindexing was started, `false` if it was already running for [objectType]
     */
    fun reindexAsync(objectType: ZoekObjectType): Boolean {
        if (!reindexingViewfinder.add(objectType)) {
            LOG.warning(ReindexEvent.ReindexingNotStarted(objectType = objectType))
            return false
        }
        coroutineScope.launch {
            try {
                reindexReserved(objectType)
            } finally {
                reindexingViewfinder.remove(objectType)
            }
        }
        return true
    }

    /**
     * Reindexes [objectType], unless it is already in progress.
     *
     * @return `false` if the reindex was aborted, `true` if it finished or was already in progress, since the
     * reindex that is in progress reports its own outcome
     */
    fun reindex(objectType: ZoekObjectType): Boolean {
        if (!reindexingViewfinder.add(objectType)) {
            LOG.warning(ReindexEvent.ReindexingNotStarted(objectType = objectType))
            return true
        }
        try {
            return reindexReserved(objectType)
        } finally {
            reindexingViewfinder.remove(objectType)
        }
    }

    /**
     * Performs [objectType]'s reindex. Only called once [objectType] has been reserved in
     * [reindexingViewfinder], by either [reindex] or [reindexAsync].
     *
     * @return `true` if the reindex finished, `false` if it was aborted
     */
    private fun reindexReserved(objectType: ZoekObjectType): Boolean =
        runAsSystemUser {
            LOG.info(reindexSupportService.reindexStarted(objectType))
            val summary = when (objectType) {
                ZoekObjectType.ZAAK -> reindexSupportService.reindexAllZaken()
                ZoekObjectType.DOCUMENT -> reindexSupportService.reindexAllInformatieobjecten()
                ZoekObjectType.TAAK -> reindexSupportService.reindexAllTaken()
            }
            reindexSupportService.finishReindex(objectType, summary).also { isFinished ->
                if (isFinished) searchIndexChangeNotifier.reindexed(objectType)
            }
        }

    /**
     * Reindexes the zaak and, when [inclusiefTaken], its open taken, sharing one memoized
     * `zaakAutorisatieGegevens` lookup between the zaak and all of its open taken instead of
     * each conversion deriving the flag on its own.
     *
     * @return `true` if the zaak itself was indexed successfully, `false` if that failed (already
     * logged by [ReindexSupportService.continueOnExceptions]). Whether its taken were reindexed
     * successfully is not part of this signal: a taak failure never aborts the remaining taken either,
     * consistent with [addOrUpdateTakenForZaak].
     */
    fun addOrUpdateZaak(zaakUUID: UUID, inclusiefTaken: Boolean): Boolean {
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        val isZaakIndexed = addOrUpdateZaak(zaakUUID, zaakAutorisatieGegevens)
        if (inclusiefTaken) {
            flowableTaskService.listOpenTasksForZaak(zaakUUID)
                .map { it.id }
                .forEach { addOrUpdateTaak(it, zaakAutorisatieGegevens) }
        }
        return isZaakIndexed
    }

    /**
     * Like [addOrUpdateZaak], for a caller that tries again itself when indexing fails, such as the handler of a
     * notification. Every failure, to read from Open Zaak or Flowable or to write to Solr, is thrown as it is, so that
     * the caller can tell a `404` apart; the objects are not put in [SearchIndexRetries], so that they are not tried
     * again twice. A failed taak does not stop the other taken: the first failure is thrown after all of them.
     */
    fun addOrUpdateZaakOrFail(zaakUUID: UUID, inclusiefTaken: Boolean) {
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        indexZaakOrFail(zaakUUID, zaakAutorisatieGegevens)
        if (inclusiefTaken) {
            flowableTaskService.listOpenTasksForZaak(zaakUUID).runEachThenThrowFirstFailure {
                indexTaakOrFail(it.id, zaakAutorisatieGegevens)
            }
        }
    }

    /**
     * Like [addOrUpdateZaakWithTaken], for a caller that tries again itself when indexing fails; see
     * [addOrUpdateZaakOrFail].
     */
    fun addOrUpdateZaakWithTakenOrFail(zaakUUID: UUID) {
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        indexZaakOrFail(zaakUUID, zaakAutorisatieGegevens)
        addOrUpdateTakenForZaakOrFail(zaakUUID, zaakAutorisatieGegevens)
    }

    /**
     * Like [addOrUpdateTakenForZaak], for a caller that tries again itself when indexing fails; see
     * [addOrUpdateZaakOrFail].
     */
    fun addOrUpdateTakenForZaakOrFail(
        zaakUUID: UUID,
        zaakAutorisatieGegevens: ((UUID) -> ZaakAutorisatieGegevens)? = null
    ) {
        val resolvedZaakAutorisatieGegevens =
            zaakAutorisatieGegevens ?: reindexSupportService.memoizedZaakAutorisatieGegevens()
        flowableTaskService.listTasksForZaak(zaakUUID).runEachThenThrowFirstFailure {
            if (it.isOpen()) {
                indexTaakOrFail(it.id, resolvedZaakAutorisatieGegevens)
            } else {
                removeOrFail(ZoekObjectType.TAAK, it.id)
            }
        }
    }

    /**
     * Reindexes the zaak and, through [addOrUpdateTakenForZaak], all of its taken, sharing one memoized
     * `zaakAutorisatieGegevens` lookup between the zaak and its taken.
     */
    fun addOrUpdateZaakWithTaken(zaakUUID: UUID) {
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        addOrUpdateZaak(zaakUUID, zaakAutorisatieGegevens)
        addOrUpdateTakenForZaak(zaakUUID, zaakAutorisatieGegevens)
    }

    /**
     * Like [addOrUpdateZaak], but throws [IndexingException] when indexing the zaak itself failed,
     * for REST callers that must surface a Solr failure as an HTTP 500 instead of silently
     * responding with success.
     */
    fun addOrUpdateZaakOrThrow(zaakUUID: UUID, inclusiefTaken: Boolean) {
        if (!addOrUpdateZaak(zaakUUID, inclusiefTaken)) {
            throw IndexingException("[${ZoekObjectType.ZAAK}] Failed to index zaak '$zaakUUID'")
        }
    }

    /**
     * Reindexes the open taken of a zaak and removes its finished taken from the index, sharing one
     * memoized `zaakAutorisatieGegevens` lookup across all of them. A completed taak is already removed
     * on completion, by [nl.info.zac.flowable.cmmn.CompleteTaskInterceptor] and
     * [nl.info.zac.flowable.bpmn.UserTaskCompletionListener], but a taak that is terminated with its
     * zaak is not, and would otherwise keep a stale zaakspecifiek geautoriseerd flag.
     */
    fun addOrUpdateTakenForZaak(
        zaakUUID: UUID,
        zaakAutorisatieGegevens: ((UUID) -> ZaakAutorisatieGegevens)? = null
    ) {
        val resolvedZaakAutorisatieGegevens =
            zaakAutorisatieGegevens ?: reindexSupportService.memoizedZaakAutorisatieGegevens()
        flowableTaskService.listTasksForZaak(zaakUUID).forEach {
            if (it.isOpen()) {
                addOrUpdateTaak(it.id, resolvedZaakAutorisatieGegevens)
            } else {
                reindexSupportService.continueOnExceptions(ZoekObjectType.TAAK) { removeTaak(it.id) }
            }
        }
    }

    /**
     * Reindexes a zaak together with everything whose search visibility follows from it, e.g. after the medewerkers
     * who may see a zaakspecifiek geautoriseerde zaak changed.
     */
    fun addOrUpdateZaakWithTakenAndInformatieobjecten(zaakUUID: UUID) {
        addOrUpdateZaakWithTaken(zaakUUID)
        addOrUpdateInformatieobjectenForZaak(zaakUUID)
    }

    fun addOrUpdateTakenAndInformatieobjectenForZaak(zaakUUID: UUID) {
        addOrUpdateTakenForZaak(zaakUUID)
        addOrUpdateInformatieobjectenForZaak(zaakUUID)
    }

    /**
     * For a caller that tries again itself when indexing fails; see [addOrUpdateZaakOrFail].
     */
    fun addOrUpdateInformatieobjectOrFail(informatieobjectUUID: UUID) =
        addToSolrIndexAndNotify(
            listOf(documentZoekObjectConverter.convert(informatieobjectUUID.toString())),
            performCommit = false
        )

    /**
     * For a caller that tries again itself when indexing fails; see [addOrUpdateZaakOrFail].
     */
    fun addOrUpdateInformatieobjectByZaakinformatieobjectOrFail(zaakinformatieobjectUUID: UUID) =
        addOrUpdateInformatieobjectOrFail(
            zrcClientService.readZaakinformatieobject(zaakinformatieobjectUUID).informatieobject.extractUuid()
        )

    /**
     * Reindexes every document of a zaak, memoizing the `zaakAutorisatieGegevens` flag per zaak
     * UUID so that documents linked to the same zaak share one lookup, instead of each document's
     * conversion deriving the flag on its own. The flag is still looked up for whichever zaak
     * [DocumentZoekObjectConverter.convert] actually resolves the document against, since a document
     * can be linked to a zaak other than [zaakUUID].
     */
    fun addOrUpdateInformatieobjectenForZaak(zaakUUID: UUID) {
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        zrcClientService.listZaakinformatieobjecten(zrcClientService.readZaak(zaakUUID)).forEach {
            val informatieobjectId = it.informatieobject.extractUuid().toString()
            reindexSupportService.continueOnExceptions(ZoekObjectType.DOCUMENT) {
                retryLaterOnFailure(ZoekObjectType.DOCUMENT, informatieobjectId) {
                    addToSolrIndexAndNotify(
                        listOf(
                            reindexSupportService.continueOnExceptions(ZoekObjectType.DOCUMENT) {
                                retryLaterOnFailure(ZoekObjectType.DOCUMENT, informatieobjectId) {
                                    documentZoekObjectConverter.convert(informatieobjectId, zaakAutorisatieGegevens)
                                }
                            }
                        ),
                        performCommit = false
                    )
                }
            }
        }
    }

    /**
     * Launches [addOrUpdateInformatieobjectenForZaak] in the background on [coroutineScope] as a unit of work and
     * returns immediately. A failure that escapes it is in the record of that unit of work.
     */
    fun addOrUpdateInformatieobjectenForZaakAsync(zaakUUID: UUID) {
        coroutineScope.launch(unitOfWorkExceptionHandler) {
            ZacLogger.withUnitOfWork(UnitOfWorkType.COROUTINE) {
                runAsSystemUser { addOrUpdateInformatieobjectenForZaak(zaakUUID) }
            }
        }
    }

    fun addOrUpdateTaak(taskID: String) = indexeerDirect(taskID, ZoekObjectType.TAAK, false)

    /**
     * Converts and indexes [taskID], looking up the zaakspecifiek geautoriseerd flag through
     * [zaakAutorisatieGegevens] instead of always deriving it directly. Used by [addOrUpdateZaak]
     * and [addOrUpdateTakenForZaak] to share one memoized lookup across the taken of one zaak.
     */
    private fun addOrUpdateZaak(zaakUUID: UUID, zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens) =
        reindexSupportService.continueOnExceptions(ZoekObjectType.ZAAK) {
            retryLaterOnFailure(ZoekObjectType.ZAAK, zaakUUID.toString()) {
                addToSolrIndexAndNotify(
                    listOf(
                        reindexSupportService.continueOnExceptions(ZoekObjectType.ZAAK) {
                            retryLaterOnFailure(ZoekObjectType.ZAAK, zaakUUID.toString()) {
                                zaakZoekObjectConverter.convert(zaakUUID.toString(), zaakAutorisatieGegevens)
                            }
                        }
                    ),
                    performCommit = false
                )
            }
        } != null

    private fun addOrUpdateTaak(taskID: String, zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens) =
        reindexSupportService.continueOnExceptions(ZoekObjectType.TAAK) {
            retryLaterOnFailure(ZoekObjectType.TAAK, taskID) {
                addToSolrIndexAndNotify(
                    listOf(
                        reindexSupportService.continueOnExceptions(ZoekObjectType.TAAK) {
                            retryLaterOnFailure(ZoekObjectType.TAAK, taskID) {
                                taakZoekObjectConverter.convert(taskID, zaakAutorisatieGegevens)
                            }
                        }
                    ),
                    performCommit = false
                )
            }
        }

    /**
     * Reindexes the documents that the index links to the zaak, and removes those that are no longer linked to a zaak
     * or no longer exist. Used when a link between a zaak and a document was deleted, because the deleted link
     * cannot be read to find its document. Commits first, because a document that was indexed but not committed yet
     * would otherwise not be found, and become searchable after its link was deleted.
     */
    fun refreshInformatieobjectenIndexedForZaak(zaakUUID: UUID) {
        reindexSupportService.softCommit()
        val zaakAutorisatieGegevens = reindexSupportService.memoizedZaakAutorisatieGegevens()
        reindexSupportService.listDocumentIdsIndexedForZaak(zaakUUID).runEachThenThrowFirstFailure { informatieobjectId ->
            refreshInformatieobject(informatieobjectId, zaakAutorisatieGegevens)
        }
    }

    private fun refreshInformatieobject(
        informatieobjectId: String,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ) {
        val zoekObject = documentZoekObjectConverter.convertUnlessDeleted(informatieobjectId, zaakAutorisatieGegevens)
        if (zoekObject == null) {
            remove(ZoekObjectType.DOCUMENT, informatieobjectId)
        } else {
            retryLaterOnFailure(ZoekObjectType.DOCUMENT, informatieobjectId) {
                addToSolrIndexAndNotify(listOf(zoekObject), performCommit = false)
            }
        }
    }

    fun removeZaak(zaakUUID: UUID) = remove(ZoekObjectType.ZAAK, zaakUUID.toString())

    fun removeInformatieobject(informatieobjectUUID: UUID) =
        remove(ZoekObjectType.DOCUMENT, informatieobjectUUID.toString())

    fun removeTaak(taskID: String) = remove(ZoekObjectType.TAAK, taskID)

    private fun remove(objectType: ZoekObjectType, objectId: String) {
        try {
            removeOrFail(objectType, objectId)
        } catch (indexingException: IndexingException) {
            searchIndexRetries.removalFailed(objectType, objectId)
            throw indexingException
        }
    }

    private fun removeOrFail(objectType: ZoekObjectType, objectId: String) {
        reindexSupportService.removeFromSolrIndex(objectId)
        searchIndexRetries.succeeded(objectType, objectId)
        searchIndexChangeNotifier.removed(objectType)
    }

    private fun indexZaakOrFail(zaakUUID: UUID, zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens) =
        addToSolrIndexAndNotify(
            listOf(zaakZoekObjectConverter.convert(zaakUUID.toString(), zaakAutorisatieGegevens)),
            performCommit = false
        )

    private fun indexTaakOrFail(taskID: String, zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens) =
        addToSolrIndexAndNotify(
            listOf(taakZoekObjectConverter.convert(taskID, zaakAutorisatieGegevens)),
            performCommit = false
        )

    /**
     * Runs [action] for every element, also after one failed, and then throws the first failure, with the others
     * added as suppressed.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun <T> Iterable<T>.runEachThenThrowFirstFailure(action: (T) -> Unit) {
        val failures = mapNotNull { element ->
            try {
                action(element)
                null
            } catch (runtimeException: RuntimeException) {
                runtimeException
            }
        }
        failures.firstOrNull()?.let { firstFailure ->
            failures.drop(1).forEach(firstFailure::addSuppressed)
            throw firstFailure
        }
    }

    private fun addToSolrIndexAndNotify(zoekObjecten: List<ZoekObject?>, performCommit: Boolean) {
        reindexSupportService.addToSolrIndex(zoekObjecten, performCommit)
        searchIndexChangeNotifier.indexed(zoekObjecten.filterNotNull())
    }

    fun commit() = reindexSupportService.commit()

    fun softCommit() = reindexSupportService.softCommit()
}
