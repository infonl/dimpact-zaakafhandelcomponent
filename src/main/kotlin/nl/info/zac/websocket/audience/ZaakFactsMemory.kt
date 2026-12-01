/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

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
    /**
     * The number of the last change of readers of any zaak.
     */
    fun lastChange(): Long

    /**
     * The facts of the zaak, when they were read recently enough to route an event with them at [now] and no change
     * of its readers came after the read started.
     */
    fun currentFacts(zaakUuid: UUID, now: Instant): ZaakFacts?

    /**
     * Every set of facts that decided who could read the zaak lately: those read last and, for every change of its
     * readers whose event was not routed yet, those before the change. Empty when the zaak was not seen lately.
     */
    fun lastKnownFacts(zaakUuid: UUID, now: Instant): List<ZaakFacts>

    /**
     * Remembers [facts] as read at [now], by a read that started after change [readAfterChange]. A read that started
     * before a later change of the readers, or before a read that is remembered already, is not taken as current.
     */
    fun remember(zaakUuid: UUID, facts: ZaakFacts, now: Instant, readAfterChange: Long)

    /**
     * A write changed who may read the zaak: its facts are no longer current, and the readers before the change are
     * kept for the event of the change.
     */
    fun forgetCurrentFacts(zaakUuid: UUID, now: Instant)

    /**
     * The event of the changes of readers up to [lastRoutedChange] reached the readers before them, so their facts
     * are no longer needed.
     */
    fun readershipChangesRouted(zaakUuid: UUID, lastRoutedChange: Long)
}
