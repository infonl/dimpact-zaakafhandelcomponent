/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.zaak.model

import jakarta.json.bind.annotation.JsonbProperty
import nl.info.zac.app.policy.model.RestZaakRechten
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.zaak.model.RelatieType
import java.time.LocalDate

@AllOpen
@NoArgConstructor
data class RestGerelateerdeZaak(
    var relatieType: RelatieType? = null,

    var identificatie: String? = null,

    @get:JsonbProperty("isZaakspecifiekGeautoriseerd")
    var isZaakspecifiekGeautoriseerd: Boolean = false,

    var zaaktypeOmschrijving: String? = null,

    var statustypeOmschrijving: String? = null,

    var startdatum: LocalDate? = null,

    var rechten: RestZaakRechten? = null,

    var canOntkoppelen: Boolean = false,

    var omschrijving: String? = null
)
