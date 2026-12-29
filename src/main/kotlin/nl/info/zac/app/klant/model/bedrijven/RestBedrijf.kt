/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.klant.model.bedrijven

import nl.info.client.kvk.model.BedrijfType
import nl.info.client.kvk.zoeken.model.generated.AdresType
import nl.info.client.kvk.zoeken.model.generated.ResultaatItem
import nl.info.zac.app.klant.model.klant.RestKlant
import nl.info.zac.app.shared.RestResultaat
import nl.info.zac.identification.IdentificatieType
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NON_BREAKING_SPACE
import nl.info.zac.util.NoArgConstructor

@AllOpen
@NoArgConstructor
data class RestBedrijf(
    var vestigingsnummer: String? = null,
    var kvkNummer: String? = null,
    var rsin: String? = null,
    var adres: RestBedrijfAdres? = null,
    var type: BedrijfType? = null,
    override var emailadres: String? = null,
    override var naam: String? = null,
    override var telefoonnummer: String? = null
) : RestKlant {
    /**
     * If a [vestigingsnummer] is present (with or without a (KVK nummer)[kvkNummer]), we return a vestiging type,
     * if we either have a (KVK nummer)[kvkNummer] or an (RSIN)[rsin] we return a rechtspersoon (RSIN) type.
     * If none of these are present (invalid bedrijf) we return null.
     */
    override fun getIdentificatieType(): IdentificatieType? =
        if (vestigingsnummer != null) {
            IdentificatieType.VN
        } else if (kvkNummer != null || rsin != null) {
            IdentificatieType.RSIN
        } else {
            // invalid bedrijf without any identification. should never happen but we currently lack proper validation
            null
        }
}

fun ResultaatItem.toRestBedrijf(): RestBedrijf {
    val adresType = this.adres?.binnenlandsAdres?.type ?: this.adres?.buitenlandsAdres?.type
    val isBezoekadres = adresType == AdresType.BEZOEKADRES
    val volledigAdres = if (isBezoekadres) this.toAddress() else null
    return RestBedrijf(
        kvkNummer = this.kvkNummer,
        vestigingsnummer = this.vestigingsnummer,
        naam = this.toName(),
        rsin = this.rsin,
        type = BedrijfType.fromValue(this.type),
        adres = volledigAdres?.let {
            RestBedrijfAdres(
                type = RestBedrijfAdresType.BEZOEKADRES,
                isAfgeschermd = false,
                volledigAdres = it,
                postcode = this.adres?.binnenlandsAdres?.postcode
            )
        }
    )
}

fun List<RestBedrijf>.toRestResultaat() = RestResultaat(this)

private fun ResultaatItem.toName(): String =
    this.naam.replace(" ", NON_BREAKING_SPACE)

private fun ResultaatItem.toAddress(): String? =
    this.adres?.binnenlandsAdres?.toFormattedAddress()
        ?: this.adres?.buitenlandsAdres?.toFormattedAddress()
