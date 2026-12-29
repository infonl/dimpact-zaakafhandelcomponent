/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.zaak.model

import jakarta.json.bind.annotation.JsonbProperty
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.ztc.model.generated.AfleidingswijzeEnum
import nl.info.client.zgw.ztc.model.generated.ResultaatType
import nl.info.zac.app.shared.toNullableEnumWithSameName
import nl.info.zac.time.format
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.zaak.model.ZaaktypeResultaattype
import java.time.Period
import java.util.UUID

@AllOpen
@NoArgConstructor
data class RestResultaattype(
    var id: UUID,
    var naam: String? = null,
    var naamGeneriek: String? = null,

    @get:JsonbProperty("isVervaldatumBesluitVerplicht")
    @set:JsonbProperty("isVervaldatumBesluitVerplicht")
    var isVervaldatumBesluitVerplicht: Boolean,

    @get:JsonbProperty("isDatumKenmerkVerplicht")
    @set:JsonbProperty("isDatumKenmerkVerplicht")
    var isDatumKenmerkVerplicht: Boolean,

    var datumKenmerkOmschrijving: String? = null,

    @get:JsonbProperty("isBesluitVerplicht")
    @set:JsonbProperty("isBesluitVerplicht")
    var isBesluitVerplicht: Boolean,

    var toelichting: String? = null,
    var archiefNominatie: RestArchiefnominatie? = null,
    var archiefTermijn: String? = null,
    var selectielijst: String? = null,
    var bronArchiefprocedure: RestBrondatumArchiefprocedure? = null,
)

fun ResultaatType.toRestResultaatType() = RestResultaattype(
    id = this.url.extractUuid(),
    naam = this.omschrijving,
    naamGeneriek = this.omschrijvingGeneriek,
    toelichting = this.toelichting,
    archiefNominatie = this.archiefnominatie.toNullableEnumWithSameName(),
    archiefTermijn = this.archiefactietermijn?.let {
        Period.parse(it).format()
    },
    bronArchiefprocedure = this.brondatumArchiefprocedure?.toRestBrondatumArchiefprocedure(),
    isBesluitVerplicht = this.isBesluitVerplicht(),
    isVervaldatumBesluitVerplicht = this.isVervaldatumBesluitVerplicht(),
    isDatumKenmerkVerplicht = this.isDatumKenmerkVerplicht()
)

fun List<ResultaatType>.toRestResultaatTypes(): List<RestResultaattype> = this.map { it.toRestResultaatType() }

fun ResultaatType.isBesluitVerplicht() = brondatumArchiefprocedure?.afleidingswijze?.let {
    it == AfleidingswijzeEnum.VERVALDATUM_BESLUIT || it == AfleidingswijzeEnum.INGANGSDATUM_BESLUIT
} == true

fun ResultaatType.isVervaldatumBesluitVerplicht() = brondatumArchiefprocedure?.afleidingswijze?.let {
    it == AfleidingswijzeEnum.VERVALDATUM_BESLUIT
} == true

fun ResultaatType.isDatumKenmerkVerplicht() = brondatumArchiefprocedure?.afleidingswijze?.let {
    it == AfleidingswijzeEnum.EIGENSCHAP
} == true

fun ZaaktypeResultaattype.toRestResultaatType() = resultaatType.toRestResultaatType().apply {
    datumKenmerkOmschrijving = this@toRestResultaatType.datumKenmerkOmschrijving
}
