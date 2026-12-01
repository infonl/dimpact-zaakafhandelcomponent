/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import io.kotest.core.spec.style.BehaviorSpec
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import java.time.Duration

class SearchIndexRetrySchedulerTest : BehaviorSpec({
    given("ZAC that starts") {
        val indexingService = mockk<IndexingService>()
        every { indexingService.retryFailedIndexingEvery(any()) } just runs
        val scheduler = SearchIndexRetryScheduler(indexingService)

        `when`("the application scope is initialized") {
            scheduler.onStartup(Any())

            then("the failed indexing is retried every 30 seconds in the background work of the indexing service") {
                verify(exactly = 1) { indexingService.retryFailedIndexingEvery(Duration.ofSeconds(30)) }
            }
        }
    }
})
