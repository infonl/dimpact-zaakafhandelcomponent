/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import jakarta.enterprise.event.Event
import java.util.UUID

/**
 * A synchronous CDI event, fired by every write that can change who may read the zaak, such as a change of its
 * behandelaar or its zaakspecifiek geautoriseerde medewerkers, so that the next screen event of the zaak is routed
 * with the new facts. A write that can take readers away also fires it [isAboutToChange] before it starts, because
 * after the write nobody can read who the readers were.
 */
data class ZaakReadershipChanged(val zaakUuid: UUID, val isAboutToChange: Boolean = false)

/**
 * Runs [change], a write that can take readers of the zaak away, between a [ZaakReadershipChanged] that it is about
 * to change and one that it changed, also when the write fails halfway.
 */
fun <T> Event<ZaakReadershipChanged>.changeReadership(zaakUuid: UUID, change: () -> T): T {
    fire(ZaakReadershipChanged(zaakUuid, isAboutToChange = true))
    try {
        return change()
    } finally {
        fire(ZaakReadershipChanged(zaakUuid))
    }
}
