/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.Initialized
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import nl.info.zac.authentication.runAsSystemUser
import nl.info.zac.log.ZacLogger
import nl.info.zac.search.log.SearchIndexRetryRoundFailed
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Periodically indexes the objects whose indexing failed again, so that a change made while Solr or Keycloak was
 * down reaches the search index, and its `ZOEKINDEX` event the open lists, once they are back.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class SearchIndexRetryScheduler @Inject constructor(
    private val indexingService: IndexingService
) {
    companion object {
        private val LOG = ZacLogger.getLogger(SearchIndexRetryScheduler::class)
        const val RETRY_INTERVAL_SECONDS = 30L
    }

    private lateinit var executor: ScheduledExecutorService

    // Nothing else injects this bean, so without observing this event CDI would never create it.
    fun onStartup(@Observes @Initialized(ApplicationScoped::class) @Suppress("UNUSED_PARAMETER") event: Any) = Unit

    @PostConstruct
    fun start() {
        executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "search-index-retry").apply { isDaemon = true }
        }
        executor.scheduleWithFixedDelay(::retry, RETRY_INTERVAL_SECONDS, RETRY_INTERVAL_SECONDS, TimeUnit.SECONDS)
    }

    @PreDestroy
    fun stop() {
        if (this::executor.isInitialized) {
            executor.shutdownNow()
        }
    }

    /**
     * An exception that escapes would cancel all later runs of the scheduled task.
     */
    @Suppress("TooGenericExceptionCaught")
    internal fun retry() {
        try {
            runAsSystemUser { indexingService.retryFailedIndexing() }
        } catch (exception: RuntimeException) {
            LOG.warning(SearchIndexRetryRoundFailed, exception)
        }
    }
}
