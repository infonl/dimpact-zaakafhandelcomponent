/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.search.model

import jakarta.json.bind.annotation.JsonbProperty
import nl.info.zac.app.policy.model.RestTaakRechten
import nl.info.zac.app.policy.model.toRestTaakRechten
import nl.info.zac.policy.output.TaakRechten
import nl.info.zac.search.model.zoekobject.TaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.task.model.TaakStatus
import nl.info.zac.time.toLocalDate
import org.eclipse.microprofile.openapi.annotations.media.Schema
import java.time.LocalDate

// The REST operations only declare the base type, so without this annotation the type is not in the OpenAPI spec.
@Schema(name = "RestTaakZoekObject")
data class RestTaakZoekObject(
    override val id: String,
    override val type: ZoekObjectType,
    override val identificatie: String? = null,
    val naam: String? = null,
    val toelichting: String? = null,
    val status: TaakStatus? = null,
    val zaakUuid: String,
    val zaakIdentificatie: String? = null,
    val zaakOmschrijving: String? = null,
    val zaakToelichting: String? = null,

    @get:JsonbProperty("isZaakspecifiekGeautoriseerd")
    val isZaakspecifiekGeautoriseerd: Boolean = false,

    val zaaktypeUuid: String? = null,
    val zaaktypeIdentificatie: String? = null,
    val zaaktypeOmschrijving: String? = null,
    val creatiedatum: LocalDate? = null,
    val toekenningsdatum: LocalDate? = null,
    val fataledatum: LocalDate? = null,
    val groepID: String? = null,
    val groepNaam: String? = null,
    val behandelaarNaam: String? = null,
    val behandelaarGebruikersnaam: String? = null,
    val taakData: List<String>? = null,
    val taakInformatie: List<String>? = null,
    val rechten: RestTaakRechten
) : AbstractRestZoekObject(id, type, identificatie)

fun TaakZoekObject.toRestTaakZoekObject(taakRechten: TaakRechten) = RestTaakZoekObject(
    id = this@toRestTaakZoekObject.getObjectId(),
    type = this@toRestTaakZoekObject.getType(),
    naam = this@toRestTaakZoekObject.naam,
    status = this@toRestTaakZoekObject.getStatus(),
    toelichting = this@toRestTaakZoekObject.toelichting,
    creatiedatum = this@toRestTaakZoekObject.creatiedatum?.toLocalDate(),
    toekenningsdatum = this@toRestTaakZoekObject.toekenningsdatum?.toLocalDate(),
    fataledatum = this@toRestTaakZoekObject.fataledatum?.toLocalDate(),
    groepID = this@toRestTaakZoekObject.groepID,
    groepNaam = this@toRestTaakZoekObject.groepNaam,
    behandelaarNaam = this@toRestTaakZoekObject.behandelaarNaam,
    behandelaarGebruikersnaam = this@toRestTaakZoekObject.behandelaarGebruikersnaam,
    zaaktypeOmschrijving = this@toRestTaakZoekObject.zaaktypeOmschrijving,
    zaakIdentificatie = this@toRestTaakZoekObject.zaakIdentificatie,
    zaakUuid = checkNotNull(this@toRestTaakZoekObject.zaakUUID) { "A taak in the search index must have a zaak UUID" },
    zaakToelichting = this@toRestTaakZoekObject.zaakToelichting,
    zaakOmschrijving = this@toRestTaakZoekObject.zaakOmschrijving,
    isZaakspecifiekGeautoriseerd = this@toRestTaakZoekObject.isZaakspecifiekGeautoriseerd,
    rechten = taakRechten.toRestTaakRechten()
)
