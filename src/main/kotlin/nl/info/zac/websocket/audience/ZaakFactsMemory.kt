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
 */
interface ZaakFactsMemory {
    /**
     * The facts of the zaak, when they were read recently enough to route an event with them at [now] and no write
     * changed who may read the zaak since.
     */
    fun currentFacts(zaakUuid: UUID, now: Instant): ZaakFacts?

    /**
     * Every set of facts that decided who could read the zaak lately: those read last and, after a change of its
     * readers, those before the change. Empty when the zaak was not seen lately.
     */
    fun lastKnownFacts(zaakUuid: UUID, now: Instant): List<ZaakFacts>

    /**
     * Remembers [facts] as read at [now]. Once [isReadershipChangeRouted], the facts from before a change of the
     * readers are forgotten.
     */
    fun remember(zaakUuid: UUID, facts: ZaakFacts, now: Instant, isReadershipChangeRouted: Boolean)

    /**
     * A write changed who may read the zaak: its facts are no longer current, and the readers before the change are
     * kept for the event of the change.
     */
    fun forgetCurrentFacts(zaakUuid: UUID)
}
