/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.policy.input

import jakarta.json.bind.annotation.JsonbProperty

data class ScreenEventOntvangersInput(
    @field:JsonbProperty("vragen")
    val vragen: List<ScreenEventOntvangersVraag>
)
