/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Remembers the facts of at most [MAX_REMEMBERED_ZAKEN] zaken in the memory of this replica. Facts are current for
 * [ZAAK_FACTS_TIME_TO_LIVE] and known for [ZAAK_FACTS_MEMORY].
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class InMemoryZaakFactsMemory : ZaakFactsMemory {
    companion object {
        val ZAAK_FACTS_TIME_TO_LIVE: Duration = Duration.ofSeconds(10)
        val ZAAK_FACTS_MEMORY: Duration = Duration.ofHours(1)
        const val MAX_REMEMBERED_ZAKEN = 10_000
        private const val REMEMBERED_ZAKEN_KEPT_WHEN_FULL = MAX_REMEMBERED_ZAKEN * 9 / 10
    }

    private class RememberedZaak(
        val facts: ZaakFacts,
        val readAt: Instant,
        val isCurrent: Boolean = true,
        val factsBeforeReadershipChange: ZaakFacts? = null
    ) {
        fun isKnownAt(now: Instant) = readAt.plus(ZAAK_FACTS_MEMORY).isAfter(now)
    }

    private val rememberedZaken = ConcurrentHashMap<UUID, RememberedZaak>()

    override fun currentFacts(zaakUuid: UUID, now: Instant) =
        rememberedZaken[zaakUuid]
            ?.takeIf { it.isCurrent && it.readAt.plus(ZAAK_FACTS_TIME_TO_LIVE).isAfter(now) }
            ?.facts

    override fun lastKnownFacts(zaakUuid: UUID, now: Instant) =
        rememberedZaken[zaakUuid]
            ?.takeIf { it.isKnownAt(now) }
            ?.let { listOfNotNull(it.factsBeforeReadershipChange, it.facts) }
            .orEmpty()

    override fun remember(zaakUuid: UUID, facts: ZaakFacts, now: Instant, isReadershipChangeRouted: Boolean) {
        forgetOldestWhenFull(now)
        rememberedZaken.compute(zaakUuid) { _, previous ->
            RememberedZaak(
                facts = facts,
                readAt = now,
                factsBeforeReadershipChange = previous?.factsBeforeReadershipChange?.takeUnless { isReadershipChangeRouted }
            )
        }
    }

    override fun forgetCurrentFacts(zaakUuid: UUID) {
        rememberedZaken.computeIfPresent(zaakUuid) { _, rememberedZaak ->
            RememberedZaak(
                facts = rememberedZaak.facts,
                readAt = rememberedZaak.readAt,
                isCurrent = false,
                factsBeforeReadershipChange = rememberedZaak.factsBeforeReadershipChange ?: rememberedZaak.facts
            )
        }
    }

    internal fun size() = rememberedZaken.size

    private fun forgetOldestWhenFull(now: Instant) {
        if (rememberedZaken.size < MAX_REMEMBERED_ZAKEN) return
        rememberedZaken.entries.removeIf { !it.value.isKnownAt(now) }
        val excess = rememberedZaken.size - REMEMBERED_ZAKEN_KEPT_WHEN_FULL
        if (excess > 0) {
            rememberedZaken.entries.sortedBy { it.value.readAt }.take(excess).forEach { rememberedZaken.remove(it.key) }
        }
    }
}
