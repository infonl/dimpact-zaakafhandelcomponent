/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.policy.input

/**
 * Which rule of `screen-event-ontvangers.rego` a [ScreenEventOntvangersVraag] asks: the lezen rule of the zaak,
 * taak or document policy, or a werklijst right.
 */
enum class ScreenEventOntvangersSoort {
    ZAAK,
    TAAK,
    DOCUMENT,
    WERKLIJST
}
