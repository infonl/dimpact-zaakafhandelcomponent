/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import jakarta.enterprise.context.ApplicationScoped
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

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
        const val MAX_FACTS_BEFORE_CHANGES = 20
        private const val REMEMBERED_ZAKEN_KEPT_WHEN_FULL = MAX_REMEMBERED_ZAKEN * 9 / 10
    }

    private class FactsBeforeChange(val change: Long, val facts: ZaakFacts)

    private class RememberedZaak(
        val facts: ZaakFacts?,
        val readAt: Instant,
        val readAfterChange: Long,
        val lastChange: Long,
        val factsBeforeChanges: List<FactsBeforeChange> = emptyList()
    ) {
        fun isKnownAt(now: Instant) = readAt.plus(ZAAK_FACTS_MEMORY).isAfter(now)

        fun isCurrentAt(now: Instant) =
            facts != null && lastChange <= readAfterChange && readAt.plus(ZAAK_FACTS_TIME_TO_LIVE).isAfter(now)
    }

    private val changes = AtomicLong()
    private val rememberedZaken = ConcurrentHashMap<UUID, RememberedZaak>()

    @Volatile
    private var lastForgottenChange = 0L

    override fun lastChange() = changes.get()

    override fun currentFacts(zaakUuid: UUID, now: Instant) =
        rememberedZaken[zaakUuid]?.takeIf { it.isCurrentAt(now) }?.facts

    override fun lastKnownFacts(zaakUuid: UUID, now: Instant) =
        rememberedZaken[zaakUuid]
            ?.takeIf { it.isKnownAt(now) }
            ?.let { rememberedZaak -> rememberedZaak.factsBeforeChanges.map { it.facts } + listOfNotNull(rememberedZaak.facts) }
            .orEmpty()

    override fun remember(zaakUuid: UUID, facts: ZaakFacts, now: Instant, readAfterChange: Long) {
        forgetOldestWhenFull(now)
        rememberedZaken.compute(zaakUuid) { _, previous ->
            if (previous != null && previous.readAfterChange > readAfterChange) {
                previous
            } else {
                RememberedZaak(
                    facts = facts,
                    readAt = now,
                    readAfterChange = readAfterChange,
                    lastChange = previous?.lastChange ?: lastForgottenChange,
                    factsBeforeChanges = previous?.factsBeforeChanges.orEmpty()
                )
            }
        }
    }

    override fun forgetCurrentFacts(zaakUuid: UUID, now: Instant) {
        forgetOldestWhenFull(now)
        rememberedZaken.compute(zaakUuid) { _, remembered ->
            val change = changes.incrementAndGet()
            val previous = remembered?.takeIf { it.isKnownAt(now) }
            RememberedZaak(
                facts = previous?.facts,
                readAt = previous?.readAt ?: now,
                readAfterChange = previous?.readAfterChange ?: 0L,
                lastChange = change,
                factsBeforeChanges = previous?.factsBeforeChanges.orEmpty().withFactsBefore(change, previous?.facts)
            )
        }
    }

    override fun readershipChangesRouted(zaakUuid: UUID, lastRoutedChange: Long) {
        rememberedZaken.computeIfPresent(zaakUuid) { _, rememberedZaak ->
            RememberedZaak(
                facts = rememberedZaak.facts,
                readAt = rememberedZaak.readAt,
                readAfterChange = rememberedZaak.readAfterChange,
                lastChange = rememberedZaak.lastChange,
                factsBeforeChanges = rememberedZaak.factsBeforeChanges.filter { it.change > lastRoutedChange }
            )
        }
    }

    internal fun size() = rememberedZaken.size

    /**
     * Facts with the same readers as the last ones before a change only move that entry to the newer change, so
     * that the event of the newer change still reaches those readers.
     */
    private fun List<FactsBeforeChange>.withFactsBefore(change: Long, facts: ZaakFacts?): List<FactsBeforeChange> =
        when {
            facts == null -> this
            lastOrNull()?.facts?.hasSameReadersAs(facts) == true -> dropLast(1) + FactsBeforeChange(change, facts)
            else -> (this + FactsBeforeChange(change, facts)).takeLast(MAX_FACTS_BEFORE_CHANGES)
        }

    /**
     * A read that started before a change of a zaak that is forgotten is not taken as current.
     */
    private fun forgetOldestWhenFull(now: Instant) {
        if (rememberedZaken.size < MAX_REMEMBERED_ZAKEN) return
        lastForgottenChange = changes.get()
        rememberedZaken.entries.removeIf { !it.value.isKnownAt(now) }
        val excess = rememberedZaken.size - REMEMBERED_ZAKEN_KEPT_WHEN_FULL
        if (excess > 0) {
            rememberedZaken.entries.sortedBy { it.value.readAt }.take(excess).forEach { rememberedZaken.remove(it.key) }
        }
    }
}
