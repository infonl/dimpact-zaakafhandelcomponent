/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.search.model

import nl.info.client.zgw.zrc.model.generated.ArchiefnominatieEnum
import nl.info.zac.search.model.zoekobject.DocumentZoekObject
import nl.info.zac.search.model.zoekobject.TaakZoekObject
import nl.info.zac.search.model.zoekobject.ZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.task.model.TaakStatus
import java.util.UUID

@Suppress("LongParameterList")
fun createZaakZoekObject(
    uuidAsString: String = UUID.randomUUID().toString(),
    type: ZoekObjectType = ZoekObjectType.ZAAK,
    zaaktypeIdentificatie: String = "fakeZaaktypeIdentificatie",
    zaaktypeOmschrijving: String = "fakeZaaktypeOmschrijving",
    zaaktypeUuid: String = UUID.randomUUID().toString(),
    identificatie: String = "identificatie",
    omschrijving: String = "fakeOmschrijving",
    statustypeOmschrijving: String = "fakeStatustypeOmschrijving",
    archiefNominatie: String? = ArchiefnominatieEnum.BLIJVEND_BEWAREN.toString(),
    isAfgehandeld: Boolean = false,
    indicatie: ZaakIndicatie? = null,
    behandelaarGebruikersnaam: String? = null,
    isZaakspecifiekGeautoriseerd: Boolean = false,
    zaakGeautoriseerdeMedewerkers: List<String>? = emptyList()
) = ZaakZoekObject(
    id = uuidAsString,
    type = type.name,
    identificatie = "fakeZaakIdentificatie",
    zaaktypeIdentificatie = zaaktypeIdentificatie,
    zaaktypeUuid = zaaktypeUuid,
    zaaktypeOmschrijving = zaaktypeOmschrijving
).apply {
    this.identificatie = identificatie
    this.omschrijving = omschrijving
    this.statustypeOmschrijving = statustypeOmschrijving
    this.archiefNominatie = archiefNominatie
    this.isAfgehandeld = isAfgehandeld
    this.behandelaarGebruikersnaam = behandelaarGebruikersnaam
    this.isZaakspecifiekGeautoriseerd = isZaakspecifiekGeautoriseerd
    this.zaakGeautoriseerdeMedewerkers = zaakGeautoriseerdeMedewerkers
    indicatie?.let { setIndicatie(it, true) }
}

@Suppress("LongParameterList")
fun createTaakZoekObject(
    uuidAsString: String = UUID.randomUUID().toString(),
    type: ZoekObjectType = ZoekObjectType.TAAK,
    zaaktypeIdentificatie: String = "fakeZaaktypeIdentificatie",
    zaaktypeOmschrijving: String = "fakeZaaktypeOmschrijving",
    zaaktypeUuid: String = UUID.randomUUID().toString(),
    zaakUUID: String = UUID.randomUUID().toString(),
    zaakIdentificatie: String = "identificatie",
    zaakOmschrijving: String = "fakeOmschrijving",
    behandelaarGebruikersnaam: String? = null,
    isZaakspecifiekGeautoriseerd: Boolean = false,
    zaakGeautoriseerdeMedewerkers: List<String>? = emptyList(),
    status: TaakStatus? = null
) = TaakZoekObject(
    id = uuidAsString,
    type = type.name,
    zaakUUID = zaakUUID,
    zaakIdentificatie = zaakIdentificatie,
    zaakOmschrijving = zaakOmschrijving,
    zaaktypeIdentificatie = zaaktypeIdentificatie,
    zaaktypeUuid = zaaktypeUuid,
    zaaktypeOmschrijving = zaaktypeOmschrijving
).apply {
    this.zaakIdentificatie = zaakIdentificatie
    this.zaakOmschrijving = zaakOmschrijving
    this.behandelaarGebruikersnaam = behandelaarGebruikersnaam
    this.isZaakspecifiekGeautoriseerd = isZaakspecifiekGeautoriseerd
    this.zaakGeautoriseerdeMedewerkers = zaakGeautoriseerdeMedewerkers
    status?.let { setStatus(it) }
}

@Suppress("LongParameterList")
fun createDocumentZoekObject(
    uuidAsString: String = UUID.randomUUID().toString(),
    type: ZoekObjectType = ZoekObjectType.DOCUMENT,
    zaaktypeIdentificatie: String = "fakeZaaktypeIdentificatie",
    zaaktypeOmschrijving: String = "fakeZaaktypeOmschrijving",
    zaaktypeUuid: String = UUID.randomUUID().toString(),
    zaakIdentificatie: String = "identificatie",
    zaakUuid: String = UUID.randomUUID().toString(),
    isZaakAfgehandeld: Boolean = false,
    isZaakspecifiekGeautoriseerd: Boolean = false,
    zaakGeautoriseerdeMedewerkers: List<String>? = emptyList()
) = DocumentZoekObject(
    id = uuidAsString,
    type = type.name
).apply {
    this.zaaktypeIdentificatie = zaaktypeIdentificatie
    this.zaaktypeUuid = zaaktypeUuid
    this.zaaktypeOmschrijving = zaaktypeOmschrijving
    this.zaakIdentificatie = zaakIdentificatie
    this.zaakUuid = zaakUuid
    this.isZaakAfgehandeld = isZaakAfgehandeld
    this.isZaakspecifiekGeautoriseerd = isZaakspecifiekGeautoriseerd
    this.zaakGeautoriseerdeMedewerkers = zaakGeautoriseerdeMedewerkers
}

@Suppress("LongParameterList")
fun createDocumentZoekObject(
    uuidAsString: String = UUID.randomUUID().toString(),
    type: ZoekObjectType = ZoekObjectType.DOCUMENT,
    zaaktypeIdentificatie: String = "fakeZaaktypeIdentificatie",
    zaaktypeOmschrijving: String = "fakeZaaktypeOmschrijving",
    zaaktypeUuid: String = UUID.randomUUID().toString(),
    zaakIdentificatie: String = "identificatie",
    zaakUuid: String = UUID.randomUUID().toString(),
    isZaakAfgehandeld: Boolean = false
) = DocumentZoekObject(
    id = uuidAsString,
    type = type.name
).apply {
    this.zaaktypeIdentificatie = zaaktypeIdentificatie
    this.zaaktypeUuid = zaaktypeUuid
    this.zaaktypeOmschrijving = zaaktypeOmschrijving
    this.zaakIdentificatie = zaakIdentificatie
    this.zaakUuid = zaakUuid
    this.isZaakAfgehandeld = isZaakAfgehandeld
}

fun createZaakAutorisatieGegevens(
    isZaakspecifiekGeautoriseerd: Boolean = false,
    geautoriseerdeMedewerkers: List<String> = emptyList()
) = ZaakAutorisatieGegevens(isZaakspecifiekGeautoriseerd) { geautoriseerdeMedewerkers }
