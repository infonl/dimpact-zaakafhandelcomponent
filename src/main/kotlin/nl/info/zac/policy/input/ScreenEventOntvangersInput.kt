/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.policy.input

import jakarta.json.bind.annotation.JsonbProperty

data class ScreenEventOntvangersInput(
    @field:JsonbProperty("soort")
    val soort: String,

    @field:JsonbProperty("users")
    val users: List<UserData>,

    @field:JsonbProperty("object")
    val zaakObject: ScreenEventZaakObject? = null,

    @field:JsonbProperty("geautoriseerdeMedewerkers")
    val geautoriseerdeMedewerkers: List<String> = emptyList(),

    @field:JsonbProperty("werklijstRecht")
    val werklijstRecht: String? = null
)
