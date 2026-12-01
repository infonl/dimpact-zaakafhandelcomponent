/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import nl.info.zac.search.model.ZaakAutorisatieGegevens

/**
 * The facts about a zaak that decide who may read it.
 */
class ZaakFacts(
    val zaaktypeOmschrijving: String,
    val zaakAutorisatieGegevens: ZaakAutorisatieGegevens
) {
    fun hasSameReadersAs(other: ZaakFacts) =
        zaaktypeOmschrijving == other.zaaktypeOmschrijving &&
            zaakAutorisatieGegevens.isZaakspecifiekGeautoriseerd ==
            other.zaakAutorisatieGegevens.isZaakspecifiekGeautoriseerd &&
            zaakAutorisatieGegevens.geautoriseerdeMedewerkers == other.zaakAutorisatieGegevens.geautoriseerdeMedewerkers
}
