/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.search.model.zoekobject.ZoekObjectType

class SearchIndexRetriesTest : BehaviorSpec({
    given("a failed indexing whose retry is in progress, and a newer change of the same zaak that also fails") {
        val searchIndexRetries = SearchIndexRetries()
        searchIndexRetries.indexingFailed(ZoekObjectType.ZAAK, "fakeZaakUuid")
        val (key, olderRetry) = searchIndexRetries.pending().entries.single()
        searchIndexRetries.indexingFailed(ZoekObjectType.ZAAK, "fakeZaakUuid")
        val newerRetry = searchIndexRetries.pending().getValue(key)

        `when`("the retry of the older failure succeeds") {
            searchIndexRetries.retrySucceeded(key, olderRetry)

            then("the newer failure is still retried, because the retry may have indexed the older state") {
                searchIndexRetries.pending()[key] shouldBe newerRetry
            }
        }

        `when`("the retry of the older failure fails") {
            searchIndexRetries.retryFailed(key, olderRetry)

            then("the newer failure is kept as it was, without the attempt of the older one") {
                searchIndexRetries.pending()[key] shouldBe newerRetry
            }
        }
    }

    given("a failed indexing that failed once more on retry") {
        val searchIndexRetries = SearchIndexRetries()
        searchIndexRetries.indexingFailed(ZoekObjectType.TAAK, "fakeTaskId")
        val (key, retry) = searchIndexRetries.pending().entries.single()
        searchIndexRetries.retryFailed(key, retry)
        val countedRetry = searchIndexRetries.pending().getValue(key)

        `when`("its next retry succeeds") {
            searchIndexRetries.retrySucceeded(key, countedRetry)

            then("nothing is left to retry") {
                searchIndexRetries.pending().isEmpty() shouldBe true
            }
        }
    }
})
