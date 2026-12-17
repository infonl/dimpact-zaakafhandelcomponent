/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.log.ZacLogger
import nl.info.zac.search.log.SearchIndexRetryAbandoned
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.util.AllOpen
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * The objects whose indexing failed, for example because Solr or Keycloak was down, so that
 * [SearchIndexRetryScheduler] can index them again once it works. Only the last failed change of an object is kept,
 * and only in this JVM: after a restart, a complete reindex brings the index up to date.
 */
@ApplicationScoped
@AllOpen
class SearchIndexRetries {
    companion object {
        private val LOG = ZacLogger.getLogger(SearchIndexRetries::class)
        const val MAX_ATTEMPTS = 120
        const val MAX_OBJECTS = 10_000
    }

    data class Key(val objectType: ZoekObjectType, val objectId: String)

    /**
     * Every failure gets its own [failure] number, which a counted attempt keeps, so that a retry of an older
     * failure never removes or replaces a newer failure of the same object.
     */
    data class Retry(val isRemoval: Boolean, val failure: Long, val attempts: Int = 0)

    private val retries = ConcurrentHashMap<Key, Retry>()
    private val failures = AtomicLong()

    fun indexingFailed(objectType: ZoekObjectType, objectId: String) = failed(Key(objectType, objectId), isRemoval = false)

    fun removalFailed(objectType: ZoekObjectType, objectId: String) = failed(Key(objectType, objectId), isRemoval = true)

    /**
     * A removal that succeeds makes an earlier failed indexing of the same object obsolete, and the other way round.
     */
    fun succeeded(objectType: ZoekObjectType, objectId: String) {
        retries.remove(Key(objectType, objectId))
    }

    fun pending(): Map<Key, Retry> = retries.toMap()

    /**
     * Counts a failed retry, and gives up on the object after [MAX_ATTEMPTS], so that an object that can never be
     * indexed is not retried forever.
     */
    fun retryFailed(key: Key, retry: Retry) {
        val attempts = retry.attempts + 1
        if (isLastAttempt(retry)) {
            LOG.warning(SearchIndexRetryAbandoned(zoekObjectType = key.objectType, attempts = attempts))
            retries.remove(key, retry)
        } else {
            retries.replace(key, retry, retry.copy(attempts = attempts))
        }
    }

    fun isLastAttempt(retry: Retry) = retry.attempts + 1 >= MAX_ATTEMPTS

    fun retrySucceeded(key: Key, retry: Retry) {
        retries.remove(key, retry)
    }

    private fun failed(key: Key, isRemoval: Boolean) {
        if (retries.size >= MAX_OBJECTS && !retries.containsKey(key)) {
            LOG.warning(SearchIndexRetryAbandoned(zoekObjectType = key.objectType, attempts = 0))
            return
        }
        retries[key] = Retry(isRemoval = isRemoval, failure = failures.incrementAndGet())
    }
}
