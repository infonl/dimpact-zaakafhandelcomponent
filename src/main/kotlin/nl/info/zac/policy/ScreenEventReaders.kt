/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.policy

import nl.info.zac.search.model.ZaakAutorisatieGegevens

/**
 * A group of users that the policies decide on: the users who may read a zaak, or a taak or document of it,
 * or the users with a werklijst right.
 */
sealed interface ScreenEventReaders {
    data class OfZaak(
        val kind: ScreenEventReaderKind,
        val zaaktypeOmschrijving: String,
        val zaakAutorisatieGegevens: ZaakAutorisatieGegevens
    ) : ScreenEventReaders

    data class WithWerklijstRecht(val werklijstRecht: String) : ScreenEventReaders
}
