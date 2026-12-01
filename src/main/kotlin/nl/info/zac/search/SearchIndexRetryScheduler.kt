/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.context.Initialized
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Duration

/**
 * Starts the periodic indexing of the objects whose indexing failed, so that a change made while Solr or Keycloak was
 * down reaches the search index, and its `ZOEKINDEX` event the open lists, once they are back. The rounds run in the
 * background work of [IndexingService], which stops them on shutdown.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class SearchIndexRetryScheduler @Inject constructor(
    private val indexingService: IndexingService
) {
    companion object {
        val RETRY_INTERVAL: Duration = Duration.ofSeconds(30)
    }

    fun onStartup(@Observes @Initialized(ApplicationScoped::class) @Suppress("UNUSED_PARAMETER") event: Any) {
        indexingService.retryFailedIndexingEvery(RETRY_INTERVAL)
    }
}
