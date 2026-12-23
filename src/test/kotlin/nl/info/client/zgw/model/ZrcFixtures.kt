/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.model

import nl.info.client.zgw.zrc.model.DeleteGeoJsonGeometry
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.RolMedewerker
import nl.info.client.zgw.zrc.model.RolNatuurlijkPersoon
import nl.info.client.zgw.zrc.model.RolNietNatuurlijkPersoon
import nl.info.client.zgw.zrc.model.RolOrganisatorischeEenheid
import nl.info.client.zgw.zrc.model.RolVestiging
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import nl.info.client.zgw.zrc.model.generated.AardRelatieWeergaveEnum
import nl.info.client.zgw.zrc.model.generated.ArchiefnominatieEnum
import nl.info.client.zgw.zrc.model.generated.GeometryTypeEnum
import nl.info.client.zgw.zrc.model.generated.MedewerkerIdentificatie
import nl.info.client.zgw.zrc.model.generated.NatuurlijkPersoonIdentificatie
import nl.info.client.zgw.zrc.model.generated.NietNatuurlijkPersoonIdentificatie
import nl.info.client.zgw.zrc.model.generated.Opschorting
import nl.info.client.zgw.zrc.model.generated.OrganisatorischeEenheidIdentificatie
import nl.info.client.zgw.zrc.model.generated.Resultaat
import nl.info.client.zgw.zrc.model.generated.Status
import nl.info.client.zgw.zrc.model.generated.StatusSub
import nl.info.client.zgw.zrc.model.generated.Verlenging
import nl.info.client.zgw.zrc.model.generated.VertrouwelijkheidaanduidingEnum
import nl.info.client.zgw.zrc.model.generated.VestigingIdentificatie
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObjectRequest
import nl.info.client.zgw.zrc.model.zaakobjecten.ObjectOpenbareRuimte
import nl.info.client.zgw.zrc.model.zaakobjecten.ObjectPand
import nl.info.client.zgw.zrc.model.zaakobjecten.Zaakobject
import nl.info.client.zgw.zrc.model.zaakobjecten.ZaakobjectOpenbareRuimte
import nl.info.client.zgw.zrc.model.zaakobjecten.ZaakobjectPand
import nl.info.client.zgw.zrc.model.zaakobjecten.ZaakobjectProductaanvraag
import nl.info.client.zgw.ztc.model.createRolType
import nl.info.client.zgw.ztc.model.generated.RolType
import nl.info.zac.time.ZacTime
import java.math.BigDecimal
import java.net.URI
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID

fun createMedewerkerIdentificatie(
    identificatie: String = "fakeIdentificatie",
    achternaam: String = "fakeAchternaam",
    voorletters: String = "fakeVoorletters",
    voorvoegselAchternaam: String? = null
) = MedewerkerIdentificatie().apply {
    this.identificatie = identificatie
    this.achternaam = achternaam
    this.voorletters = voorletters
    this.voorvoegselAchternaam = voorvoegselAchternaam
}

fun createNatuurlijkPersoonIdentificatie(
    bsn: String? = "fakeBsn",
    anpIdentificatie: String? = null,
    inpANummer: String? = null,
    voorvoegselGeslachtsnaam: String? = null
) = NatuurlijkPersoonIdentificatie().apply {
    this.inpBsn = bsn
    this.anpIdentificatie = anpIdentificatie
    this.inpANummer = inpANummer
    this.voorvoegselGeslachtsnaam = voorvoegselGeslachtsnaam
}

fun createNietNatuurlijkPersoonIdentificatie(
    innNnpId: String? = null,
    vestigingsnummer: String? = null,
    kvkNummer: String? = "12345678",
    annIdentificatie: String? = null
) = NietNatuurlijkPersoonIdentificatie().apply {
    this.innNnpId = innNnpId
    this.vestigingsNummer = vestigingsnummer
    this.kvkNummer = kvkNummer
    this.annIdentificatie = annIdentificatie
}

fun createOrganisatorischeEenheidIdentificatie(
    identificatie: String = "fakeIdentificatie",
    naam: String = "fakeNaam"
) = OrganisatorischeEenheidIdentificatie().apply {
    this.identificatie = identificatie
    this.naam = naam
}

fun createObjectOpenbareRuimte(
    identificatie: String = "fakeIdentificatie",
    openbareRuimteNaam: String = "fakeopenbareRuimteNaam",
    plaatsNaam: String = "fakePlaatsNaam"
) = ObjectOpenbareRuimte(
    identificatie,
    openbareRuimteNaam,
    plaatsNaam
)

fun createObjectPand(identificatie: String = "fakeIdentificatie") = ObjectPand(identificatie)

fun createOpschorting(
    reden: String? = null,
    indicatie: Boolean = false,
    eerdereOpschorting: Boolean = false
) = Opschorting(eerdereOpschorting).apply {
    this.reden = reden
    this.indicatie = indicatie
}

fun createOrganisatorischeEenheid(
    identificatie: String = "fakeIdentificatie",
    naam: String = "fakeNaam"
) = OrganisatorischeEenheidIdentificatie().apply {
    this.identificatie = identificatie
    this.naam = naam
}

fun createGeoJSONGeometryWithDeletionSupport(
    longitude: BigDecimal = BigDecimal("4.56"),
    latitude: BigDecimal = BigDecimal("1.23")
) = DeleteGeoJsonGeometry().apply {
    this.type = GeometryTypeEnum.POINT
    this.coordinates = listOf(
        longitude,
        latitude
    )
}

fun createResultaat(
    url: URI = URI("https://example.com/resultaat/${UUID.randomUUID()}"),
    uuid: UUID = UUID.randomUUID(),
    resultaatTypeURI: URI = URI("https://example.com/resultaattype/${UUID.randomUUID()}")
) = Resultaat(
    url,
    uuid
).apply {
    resultaattype = resultaatTypeURI
}

fun createRolMedewerker(
    zaakURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    rolType: RolType = createRolType(),
    roltoelichting: String = "fakeToelichting",
    medewerkerIdentificatie: MedewerkerIdentificatie? = createMedewerkerIdentificatie()
) = RolMedewerker(
    zaak = zaakURI,
    roltype = rolType,
    roltoelichting = roltoelichting,
    medewerkerIdentificatie = medewerkerIdentificatie
)

fun createRolMedewerkerForReads(
    uuid: UUID = UUID.randomUUID(),
    rolType: RolType = createRolType(),
    roltoelichting: String = "fakeToelichting",
    medewerkerIdentificatie: MedewerkerIdentificatie? = createMedewerkerIdentificatie()
) = RolMedewerker(
    uuid = uuid,
    roltype = rolType,
    roltoelichting = roltoelichting,
    betrokkeneIdentificatie = medewerkerIdentificatie
)

fun createRolNatuurlijkPersoon(
    zaakURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    rolType: RolType = createRolType(zaakTypeUri = zaakURI),
    toelichting: String = "fakeToelichting",
    natuurlijkPersoonIdentificatie: NatuurlijkPersoonIdentificatie? = createNatuurlijkPersoonIdentificatie()
) = RolNatuurlijkPersoon(
    zaak = zaakURI,
    roltype = rolType,
    roltoelichting = toelichting,
    betrokkeneIdentificatie = natuurlijkPersoonIdentificatie
)

fun createRolNatuurlijkPersoonForReads(
    uuid: UUID = UUID.randomUUID(),
    rolType: RolType = createRolType(),
    toelichting: String = "fakeToelichting",
    natuurlijkPersoonIdentificatie: NatuurlijkPersoonIdentificatie? = createNatuurlijkPersoonIdentificatie()
) = RolNatuurlijkPersoon(
    uuid = uuid,
    roltype = rolType,
    roltoelichting = toelichting,
    betrokkeneIdentificatie = natuurlijkPersoonIdentificatie
)

fun createRolNietNatuurlijkPersoon(
    zaakURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    rolType: RolType = createRolType(zaakTypeUri = zaakURI),
    toelichting: String = "fakeToelichting",
    nietNatuurlijkPersoonIdentificatie: NietNatuurlijkPersoonIdentificatie? = createNietNatuurlijkPersoonIdentificatie()
) = RolNietNatuurlijkPersoon(
    zaak = zaakURI,
    roltype = rolType,
    roltoelichting = toelichting,
    betrokkeneIdentificatie = nietNatuurlijkPersoonIdentificatie
)

fun createRolNietNatuurlijkPersoonForReads(
    uuid: UUID = UUID.randomUUID(),
    rolType: RolType = createRolType(),
    toelichting: String = "fakeToelichting",
    nietNatuurlijkPersoonIdentificatie: NietNatuurlijkPersoonIdentificatie? = createNietNatuurlijkPersoonIdentificatie()
) = RolNietNatuurlijkPersoon(
    uuid = uuid,
    roltype = rolType,
    roltoelichting = toelichting,
    betrokkeneIdentificatie = nietNatuurlijkPersoonIdentificatie
)

fun createRolOrganisatorischeEenheid(
    zaakURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    rolType: RolType = createRolType(),
    toelichting: String = "fakeToelichting",
    organisatorischeEenheidIdentificatie: OrganisatorischeEenheidIdentificatie? = createOrganisatorischeEenheid()
) = RolOrganisatorischeEenheid(
    zaak = zaakURI,
    roltype = rolType,
    roltoelichting = toelichting,
    organisatorischeEenheid = organisatorischeEenheidIdentificatie
)

fun createRolOrganisatorischeEenheidForReads(
    uuid: UUID = UUID.randomUUID(),
    rolType: RolType = createRolType(),
    roltoelichting: String = "fakeToelichting",
    organisatorischeEenheidIdentificatie: OrganisatorischeEenheidIdentificatie? =
        createOrganisatorischeEenheidIdentificatie()
) = RolOrganisatorischeEenheid(
    uuid = uuid,
    roltype = rolType,
    roltoelichting = roltoelichting,
    betrokkeneIdentificatie = organisatorischeEenheidIdentificatie
)

fun createRolVestiging(
    zaakURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    rolType: RolType = createRolType(),
    toelichting: String = "fakeToelichting",
    vestigingIdentificatie: VestigingIdentificatie? = createVestigingIdentificatie()
) = RolVestiging(
    zaak = zaakURI,
    roltype = rolType,
    roltoelichting = toelichting,
    betrokkeneIdentificatie = vestigingIdentificatie
)

@Suppress("LongParameterList")
fun createStatus(
    url: URI = URI("https://example.com/status/${UUID.randomUUID()}"),
    uuid: UUID = UUID.randomUUID(),
    indicatieLaatstGezetteStatus: Boolean = false,
    zaakinformatieobjecten: List<URI>? = null,
    statustypeUri: URI = URI("https://example.com/statustype/${UUID.randomUUID()}"),
    statusToelichting: String = "fakeStatusToelichting"
) = Status(
    url,
    uuid,
    indicatieLaatstGezetteStatus,
    zaakinformatieobjecten
).apply {
    this.statustype = statustypeUri
    this.statustoelichting = statusToelichting
}

fun createVestigingIdentificatie(
    vestigingsNummer: String = "fakeVestigingsNummer",
    handelsnaam: List<String>? = listOf("fakeHandelsnaam1", "fakeHandelsnaam2"),
    kvkNummer: String = "fakeKvkNummer"
) = VestigingIdentificatie().apply {
    this.vestigingsNummer = vestigingsNummer
    this.handelsnaam = handelsnaam
    this.kvkNummer = kvkNummer
}

@Suppress("LongParameterList")
fun createZaak(
    uuid: UUID = UUID.randomUUID(),
    zaaktypeUri: URI = URI("https://example.com/${UUID.randomUUID()}"),
    startDate: LocalDate = ZacTime.today(),
    endDate: LocalDate? = null,
    bronOrganisatie: String = "fakeBronOrganisatie",
    verantwoordelijkeOrganisatie: String = "fakeVerantwoordelijkeOrganisatie",
    archiefnominatie: ArchiefnominatieEnum? = null,
    opschorting: Opschorting? = null,
    einddatumGepland: LocalDate? = null,
    identificatie: String = "fakeIdentificatie",
    registratiedatum: LocalDate = ZacTime.today(),
    resultaat: URI? = null,
    uiterlijkeEinddatumAfdoening: LocalDate = ZacTime.today().plusDays(1),
    vertrouwelijkheidaanduiding: VertrouwelijkheidaanduidingEnum = VertrouwelijkheidaanduidingEnum.OPENBAAR,
    status: URI? = null,
    verlenging: Verlenging? = null,
    hoofdzaakUri: URI? = null,
    deelzaken: List<URI>? = null,
    omschrijving: String = "fakeOmschrijving"
) = Zaak(
    URI("https://example.com/zaak/$uuid"),
    uuid,
    endDate,
    null,
    null,
    deelzaken,
    null,
    null,
    status,
    null,
    null,
    resultaat
).apply {
    this.zaaktype = zaaktypeUri
    this.startdatum = startDate
    this.archiefnominatie = archiefnominatie
    this.opschorting = opschorting
    this.einddatumGepland = einddatumGepland
    this.identificatie = identificatie
    this.registratiedatum = registratiedatum
    this.uiterlijkeEinddatumAfdoening = uiterlijkeEinddatumAfdoening
    this.vertrouwelijkheidaanduiding = vertrouwelijkheidaanduiding
    this.verlenging = verlenging
    this.hoofdzaak = hoofdzaakUri
    this.omschrijving = omschrijving
    this.bronorganisatie = bronOrganisatie
    this.verantwoordelijkeOrganisatie = verantwoordelijkeOrganisatie
}

fun createZaakEigenschap(
    naam: String = "fakeEigenschapNaam",
    waarde: String = "fakeEigenschapWaarde",
    uuid: UUID = UUID.randomUUID()
) = ZaakEigenschap(URI("https://example.com/zaakeigenschap/$uuid"), uuid, naam).apply {
    this.waarde = waarde
}

fun createZaakobjectOpenbareRuimte(
    zaakURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    bagobjectURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    objectOpenbareRuimte: ObjectOpenbareRuimte = createObjectOpenbareRuimte(),
    url: URI = URI("https://example.com/zaakobjecten/${UUID.randomUUID()}"),
    uuid: UUID = UUID.randomUUID()
) = ZaakobjectOpenbareRuimte(
    zaak = zaakURI,
    bagobjectURI = bagobjectURI,
    objectOpenbareRuimte = objectOpenbareRuimte,
    url = url,
    uuid = uuid
)

fun createZaakInformatieobjectForCreatesAndUpdates(
    informatieobjectUUID: UUID = UUID.randomUUID(),
    zaakUUID: UUID = UUID.randomUUID(),
    informatieObjectUrl: URI = URI("https://example.com/$informatieobjectUUID"),
    zaakUrl: URI = URI("https://example.com/$zaakUUID")
) = ZaakInformatieObjectRequest().apply {
    informatieobject = informatieObjectUrl
    zaak = zaakUrl
}

@Suppress("LongParameterList")
fun createZaakInformatieobjectForReads(
    url: URI = URI("https://example.com/${UUID.randomUUID()}"),
    uuid: UUID = UUID.randomUUID(),
    informatieobject: URI = URI("https://example.com/${UUID.randomUUID()}"),
    zaak: URI = URI("https://example.com/${UUID.randomUUID()}"),
    aardRelatieWeergave: AardRelatieWeergaveEnum = AardRelatieWeergaveEnum.HOORT_BIJ_OMGEKEERD_KENT,
    registratiedatum: ZonedDateTime = ZacTime.now()
) = ZaakInformatieObject(
    url,
    uuid,
    aardRelatieWeergave,
    registratiedatum.toOffsetDateTime()
).apply {
    this.informatieobject = informatieobject
    this.zaak = zaak
}

fun createZaakobjectProductaanvraag(
    zaakURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    productaanvraagURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    url: URI = URI("https://example.com/zaakobjecten/${UUID.randomUUID()}"),
    uuid: UUID = UUID.randomUUID()
) =
    ZaakobjectProductaanvraag(
        zaak = zaakURI,
        productaanvraag = productaanvraagURI,
        url = url,
        uuid = uuid
    )

fun createZaakobjectPand(
    zaakURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    bagobjectURI: URI = URI("https://example.com/${UUID.randomUUID()}"),
    objectPand: ObjectPand = createObjectPand(),
    url: URI = URI("https://example.com/zaakobjecten/${UUID.randomUUID()}"),
    uuid: UUID = UUID.randomUUID()
) =
    ZaakobjectPand(
        zaak = zaakURI,
        bagobjectUri = bagobjectURI,
        pand = objectPand,
        url = url,
        uuid = uuid
    )

fun createZaakStatus(
    uuid: UUID = UUID.randomUUID(),
    uri: URI = URI("https://example.com/catalogus/${UUID.randomUUID()}"),
    zaakURI: URI = URI("https://example.com/catalogus/${UUID.randomUUID()}"),
    statustypeURI: URI = URI("https://example.com/catalogus/${UUID.randomUUID()}"),
    datumStatusGezet: OffsetDateTime = ZacTime.now().toOffsetDateTime()
) = Status(
    uri,
    uuid,
    false,
    emptyList()
).apply {
    this.zaak = zaakURI
    this.statustype = statustypeURI
    this.datumStatusGezet = datumStatusGezet
}

fun createZaakStatusSub(
    uuid: UUID = UUID.randomUUID(),
    url: URI = URI("https://example.com/catalogus/${UUID.randomUUID()}"),
    zaak: URI = URI("https://example.com/catalogus/${UUID.randomUUID()}"),
    indicatieLaatstGezetteStatus: Boolean = false,
    zaakinformatieobjecten: List<URI> = emptyList()
) = StatusSub(
    url,
    uuid,
    zaak,
    indicatieLaatstGezetteStatus,
    zaakinformatieobjecten
)

fun createVerlenging(
    reden: String = "fakeReden",
    duur: String = "0"
) = Verlenging().apply {
    this.reden = reden
    this.duur = duur
}

@Suppress("LongParameterList")
fun createZaakWithRelations(
    zaak: Zaak = createZaak(),
    rollen: List<Rol<*>> = emptyList(),
    status: Status? = null,
    resultaat: Resultaat? = null,
    zaakobjecten: List<Zaakobject> = emptyList(),
    zaakeigenschappen: List<ZaakEigenschap> = emptyList(),
    zaakinformatieobjecten: List<ZaakInformatieObject> = emptyList()
) = ZaakWithRelations(
    zaak = zaak,
    rollen = rollen,
    status = status,
    resultaat = resultaat,
    zaakobjecten = zaakobjecten,
    zaakeigenschappen = zaakeigenschappen,
    zaakinformatieobjecten = zaakinformatieobjecten
)
