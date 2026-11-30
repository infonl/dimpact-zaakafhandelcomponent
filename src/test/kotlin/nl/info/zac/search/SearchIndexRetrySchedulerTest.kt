/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.info.zac.log.captureLogTexts

class SearchIndexRetrySchedulerTest : BehaviorSpec({
    given("a retry round that fails unexpectedly") {
        val indexingService = mockk<IndexingService>()
        every { indexingService.retryFailedIndexing() } throws IllegalStateException("fakeMessage")
        val scheduler = SearchIndexRetryScheduler(indexingService)

        `when`("the scheduler runs the round") {
            val logRecords = captureLogTexts(SearchIndexRetryScheduler::class) { scheduler.retry() }

            then("the failure is logged instead of thrown, so that the later rounds still run") {
                verify(exactly = 1) { indexingService.retryFailedIndexing() }
                logRecords.single().message shouldBe
                    "Indexing the objects whose indexing failed before failed unexpectedly"
            }
        }
    }
})
