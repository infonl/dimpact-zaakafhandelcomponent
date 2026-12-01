/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.screenevent.audience.ScreenEventAudience
import nl.info.zac.search.model.ZaakAutorisatieGegevens

/**
 * Who may read an indexed object, as a value that two objects of the same zaaktype share, so that a commit of many
 * objects costs one OPA call per different readership.
 */
internal sealed interface Readership {
    data object Everyone : Readership

    data class ZaakReaders(
        val kind: ScreenEventReaderKind,
        val zaaktypeOmschrijving: String,
        val isZaakspecifiekGeautoriseerd: Boolean,
        val geautoriseerdeMedewerkers: List<String>
    ) : Readership {
        fun toAudience() = ScreenEventAudience.ZaakReaders(
            kind = kind,
            zaaktypeOmschrijving = zaaktypeOmschrijving,
            zaakAutorisatieGegevens = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd) { geautoriseerdeMedewerkers }
        )
    }

    companion object {
        fun ofZaak(
            kind: ScreenEventReaderKind,
            zaaktypeOmschrijving: String?,
            isZaakspecifiekGeautoriseerd: Boolean,
            geautoriseerdeMedewerkers: List<String>?
        ): Readership =
            zaaktypeOmschrijving?.let {
                ZaakReaders(
                    kind = kind,
                    zaaktypeOmschrijving = it,
                    isZaakspecifiekGeautoriseerd = isZaakspecifiekGeautoriseerd,
                    geautoriseerdeMedewerkers = if (isZaakspecifiekGeautoriseerd) {
                        geautoriseerdeMedewerkers.orEmpty().sorted()
                    } else {
                        emptyList()
                    }
                )
            } ?: Everyone
    }
}
