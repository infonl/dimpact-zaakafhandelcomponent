/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.authentication.runAsSystemUser
import nl.info.zac.event.EventingService
import nl.info.zac.log.ZacLogger
import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.screenevent.audience.ScreenEventAudience
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.search.log.SearchIndexEventSendingFailed
import nl.info.zac.search.log.SearchIndexEventSkippedOnShutdown
import nl.info.zac.search.log.SearchIndexSoftCommitFailed
import nl.info.zac.search.model.zoekobject.DocumentZoekObject
import nl.info.zac.search.model.zoekobject.TaakZoekObject
import nl.info.zac.search.model.zoekobject.ZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Makes the changes that ZAC indexes visible in Solr and then tells the open lists about them. It collects what is
 * indexed for [DEBOUNCE], makes one soft commit, and sends one `ZOEKINDEX` event per object type to the users who may
 * read one of the indexed objects. The event names the object type only. While changes keep coming, it flushes at
 * most once per [BACKOFF], so that open lists do not refetch twice a second. When the commit fails, it keeps the
 * changes and tries again after [COMMIT_RETRY].
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
@Suppress("TooManyFunctions")
class SearchIndexChangeNotifier @Inject constructor(
    private val reindexSupportService: ReindexSupportService,
    private val eventingService: EventingService
) {
    companion object {
        private val LOG = ZacLogger.getLogger(SearchIndexChangeNotifier::class)
        val DEBOUNCE: Duration = Duration.ofMillis(500)
        val BACKOFF: Duration = Duration.ofSeconds(3)
        val COMMIT_RETRY: Duration = Duration.ofSeconds(10)

        /**
         * Above this number of different readerships in one commit, the event goes to everyone, so that the audience
         * stays small enough for one OPA request.
         */
        const val MAX_READERSHIPS = 50
    }

    private val pending = ConcurrentHashMap<ZoekObjectType, MutableSet<Readership>>()
    private val isFlushScheduled = AtomicBoolean(false)
    private lateinit var executor: ScheduledExecutorService

    @Volatile
    private var lastFlushNanos: Long? = null
    internal var nanoTime: () -> Long = System::nanoTime

    @PostConstruct
    fun start() {
        executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "search-index-change-notifier").apply { isDaemon = true }
        }
    }

    @PreDestroy
    fun stop() {
        if (this::executor.isInitialized) {
            executor.shutdownNow()
        }
    }

    fun indexed(zoekObjecten: List<ZoekObject>) = zoekObjecten.forEach { record(it.getType(), readershipOf(it)) }

    /**
     * A removed object has no facts left to decide who may read it; the event about it goes to everyone. That
     * reveals nothing, because the event names the object type only.
     */
    fun removed(objectType: ZoekObjectType) = record(objectType, Readership.Everyone)

    /**
     * A complete reindex of [objectType] can change any list of that type, so the event about it goes to everyone.
     */
    fun reindexed(objectType: ZoekObjectType) = record(objectType, Readership.Everyone)

    internal fun flush() {
        isFlushScheduled.set(false)
        val changes = ZoekObjectType.entries.associateWith { pending.remove(it).orEmpty() }.filterValues { it.isNotEmpty() }
        if (changes.isEmpty()) return
        lastFlushNanos = nanoTime()
        try {
            reindexSupportService.softCommit()
        } catch (exception: IndexingException) {
            LOG.warning(SearchIndexSoftCommitFailed, exception)
            changes.forEach { (objectType, readerships) -> add(objectType, readerships) }
            scheduleFlush(COMMIT_RETRY)
            return
        }
        changes.forEach { (objectType, readerships) -> send(objectType, readerships) }
    }

    internal fun nextFlushDelay(): Duration =
        lastFlushNanos
            ?.let { Duration.ofNanos(it + BACKOFF.toNanos() - nanoTime()) }
            ?.takeIf { it > DEBOUNCE }
            ?: DEBOUNCE

    /**
     * Runs on the scheduler thread, which would keep an exception in its future without logging it, and would skip
     * the events of the other object types.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun send(objectType: ZoekObjectType, readerships: Set<Readership>) =
            try {
                runAsSystemUser {
                    eventingService.send(
                        ScreenEventType.ZOEKINDEX.updated(objectType.name).apply { audience = audienceOf(readerships) }
                    )
                }
            } catch (exception: RuntimeException) {
                LOG.warning(SearchIndexEventSendingFailed(zoekObjectType = objectType), exception)
            }

    private fun record(objectType: ZoekObjectType, readership: Readership) {
        add(objectType, setOf(readership))
        scheduleFlush(nextFlushDelay())
    }

    private fun add(objectType: ZoekObjectType, readerships: Set<Readership>) {
        // compute, not computeIfAbsent and add, so a flush cannot take the set between the two
        pending.compute(objectType) { _, pendingReaderships ->
            (pendingReaderships ?: mutableSetOf()).apply { addAll(readerships) }
        }
    }

    private fun scheduleFlush(delay: Duration) {
        if (isFlushScheduled.compareAndSet(false, true)) {
            try {
                executor.schedule(::flush, delay.toMillis(), TimeUnit.MILLISECONDS)
            } catch (exception: RejectedExecutionException) {
                isFlushScheduled.set(false)
                LOG.fine(SearchIndexEventSkippedOnShutdown, exception)
            }
        }
    }

    private fun readershipOf(zoekObject: ZoekObject) =
        when (zoekObject) {
            is ZaakZoekObject -> Readership.ofZaak(
                kind = ScreenEventReaderKind.ZAAK,
                zaaktypeOmschrijving = zoekObject.zaaktypeOmschrijving,
                isZaakspecifiekGeautoriseerd = zoekObject.isZaakspecifiekGeautoriseerd,
                geautoriseerdeMedewerkers = zoekObject.zaakGeautoriseerdeMedewerkers
            )
            is TaakZoekObject -> Readership.ofZaak(
                kind = ScreenEventReaderKind.TAAK,
                zaaktypeOmschrijving = zoekObject.zaaktypeOmschrijving,
                isZaakspecifiekGeautoriseerd = zoekObject.isZaakspecifiekGeautoriseerd,
                geautoriseerdeMedewerkers = zoekObject.zaakGeautoriseerdeMedewerkers
            )
            is DocumentZoekObject -> Readership.ofZaak(
                kind = ScreenEventReaderKind.DOCUMENT,
                zaaktypeOmschrijving = zoekObject.zaaktypeOmschrijving,
                isZaakspecifiekGeautoriseerd = zoekObject.isZaakspecifiekGeautoriseerd,
                geautoriseerdeMedewerkers = zoekObject.zaakGeautoriseerdeMedewerkers
            )
            else -> Readership.Everyone
        }

    private fun audienceOf(readerships: Set<Readership>): ScreenEventAudience =
        if (Readership.Everyone in readerships || readerships.size > MAX_READERSHIPS) {
            ScreenEventAudience.Everyone
        } else {
            ScreenEventAudience.AnyOf(readerships.filterIsInstance<Readership.ZaakReaders>().map { it.toAudience() })
        }
}
