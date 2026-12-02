/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.search.model.ZaakAutorisatieGegevens

/**
 * Who may receive a screen event.
 */
sealed interface ScreenEventAudience {
    data object Everyone : ScreenEventAudience

    data object Nobody : ScreenEventAudience

    data class User(val username: String) : ScreenEventAudience

    data class GroupMembers(val groupId: String) : ScreenEventAudience

    /**
     * The users who may read one zaak, or a taak or document of it, by the lezen rule of [kind].
     */
    data class ZaakReaders(
        val kind: ScreenEventReaderKind,
        val zaaktypeOmschrijving: String,
        val zaakAutorisatieGegevens: ZaakAutorisatieGegevens
    ) : ScreenEventAudience

    data class WerklijstReaders(val werklijstRecht: String) : ScreenEventAudience

    data class AnyOf(val audiences: List<ScreenEventAudience>) : ScreenEventAudience
}
