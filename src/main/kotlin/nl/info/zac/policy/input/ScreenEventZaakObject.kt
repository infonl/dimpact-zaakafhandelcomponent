/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.policy.input

import jakarta.json.bind.annotation.JsonbProperty

/**
 * The facts about a zaak that the lezen rules of the zaak, taak and document policies depend on.
 */
data class ScreenEventZaakObject(
    @field:JsonbProperty("zaaktype")
    val zaaktype: String,

    @get:JsonbProperty("zaakspecifiekGeautoriseerd")
    val isZaakspecifiekGeautoriseerd: Boolean
)
