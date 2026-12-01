/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import java.time.Instant
import java.util.UUID

/**
 * Remembers the [ZaakFacts] that ZAC read, so that not every screen event reads the zaak again, and so that the
 * event of a deleted zaak or of a change of its readers reaches the users who could read it before.
 *
 * Every change of the readers of a zaak gets a number that is higher than the numbers before it. A read of the facts
 * notes the [lastChange] before it starts, so that facts read before a change are never taken as current.
 */
interface ZaakFactsMemory {
    fun lastChange(): Long

    fun currentFacts(zaakUuid: UUID, now: Instant): ZaakFacts?

    fun lastKnownFacts(zaakUuid: UUID, now: Instant): List<ZaakFacts>

    fun remember(zaakUuid: UUID, facts: ZaakFacts, now: Instant, readAfterChange: Long)

    fun forgetCurrentFacts(zaakUuid: UUID, now: Instant)

    fun readershipChangesRouted(zaakUuid: UUID, lastRoutedChange: Long)
}
