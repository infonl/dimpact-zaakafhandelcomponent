/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.converter

import jakarta.inject.Inject
import jakarta.ws.rs.NotFoundException
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.generated.EnkelvoudigInformatieObject
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.zrc.model.zaakUUID
import nl.info.client.zgw.zrc.util.isOpen
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.enkelvoudiginformatieobject.EnkelvoudigInformatieObjectLockService
import nl.info.zac.identity.IdentityLookupContext
import nl.info.zac.identity.IdentityLookupSource
import nl.info.zac.identity.IdentityService
import nl.info.zac.identity.model.getFullName
import nl.info.zac.search.ReindexCache
import nl.info.zac.search.ReindexSupportService
import nl.info.zac.search.model.DocumentIndicatie
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.zoekobject.DocumentZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.time.toDate
import java.util.Date
import java.util.UUID

class DocumentZoekObjectConverter @Inject constructor(
    private val identityService: IdentityService,
    private val brcClientService: BrcClientService,
    private val ztcClientService: ZtcClientService,
    private val drcClientService: DrcClientService,
    private val zrcClientService: ZrcClientService,
    private val enkelvoudigInformatieObjectLockService: EnkelvoudigInformatieObjectLockService,
    private val reindexSupportService: ReindexSupportService
) : ZoekObjectConverter<DocumentZoekObject> {

    override fun convert(id: String): DocumentZoekObject? =
        convert(id, reindexSupportService::zaakAutorisatieGegevens)

    /**
     * Converts [id], looking up the zaak-level data through [zaakAutorisatieGegevens] for whichever zaak
     * the document actually resolves against, rather than always deriving it directly. Used by
     * [nl.info.zac.search.IndexingService.addOrUpdateInformatieobjectenForZaak] to memoize that lookup
     * per zaak UUID across the documents of one zaak.
     */
    override fun convert(
        id: String,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache?
    ) = convert(
        document = drcClientService.readEnkelvoudigInformatieobject(UUID.fromString(id)),
        zaakAutorisatieGegevens = zaakAutorisatieGegevens,
        reindexCache = reindexCache
    )

    /**
     * As [convert], but also `null` when the document itself no longer exists, while a missing zaak or type of a
     * document that does exist still throws.
     */
    fun convertUnlessDeleted(
        id: String,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens = reindexSupportService::zaakAutorisatieGegevens
    ): DocumentZoekObject? {
        val document = try {
            drcClientService.readEnkelvoudigInformatieobject(UUID.fromString(id))
        } catch (_: NotFoundException) {
            return null
        }
        return convert(document, zaakAutorisatieGegevens)
    }

    private fun convert(
        document: EnkelvoudigInformatieObject,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache? = null
    ): DocumentZoekObject? =
        zrcClientService.listZaakinformatieobjecten(document).firstOrNull()?.let { zaakInformatieobject ->
            convert(
                document = document,
                zaakInformatieobject = zaakInformatieobject,
                zaakAutorisatieGegevens = zaakAutorisatieGegevens,
                reindexCache = reindexCache
            )
        }

    /**
     * Converts the already-retrieved [document] for the zaak that [zaakInformatieobject] links it to.
     */
    fun convert(
        document: EnkelvoudigInformatieObject,
        zaakInformatieobject: ZaakInformatieObject,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache?
    ): DocumentZoekObject {
        val zaakUUID = zaakInformatieobject.zaakUUID
        val zaak = reindexCache?.readZaak(zaakUUID) { zrcClientService.readZaak(zaakUUID) }
            ?: zrcClientService.readZaak(zaakUUID)
        return convert(
            informatieobject = document,
            zaak = zaak,
            gekoppeldeZaakInformatieobject = zaakInformatieobject,
            zaakAutorisatieGegevens = zaakAutorisatieGegevens
        )
    }

    /**
     * Converts the document identified by [zaakInformatieobject], using the already-retrieved [zaak] it
     * links to, instead of independently resolving both a zaak (via [ZrcClientService.readZaak]) and a
     * `ZaakInformatieObject` (via a reverse `listZaakinformatieobjecten` lookup on the document, which
     * could resolve to a different zaak than [zaak] for a document linked to more than one zaak). Used by
     * [nl.info.zac.search.IndexingService]'s zaak-driven combined reindex, which already retrieved both
     * while listing [zaak]'s own linked documenten - so, unlike [convert]'s other overloads, there is no
     * "document has no linked zaak" case to signal here.
     */
    fun convert(
        zaakInformatieobject: ZaakInformatieObject,
        zaak: Zaak,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache? = null
    ): DocumentZoekObject {
        val documentUUID = zaakInformatieobject.informatieobject.extractUuid()
        val document = reindexCache?.readDocument(documentUUID) { drcClientService.readEnkelvoudigInformatieobject(documentUUID) }
            ?: drcClientService.readEnkelvoudigInformatieobject(documentUUID)
        return convert(
            informatieobject = document,
            zaak = zaak,
            gekoppeldeZaakInformatieobject = zaakInformatieobject,
            zaakAutorisatieGegevens = zaakAutorisatieGegevens
        )
    }

    override fun supports(objectType: ZoekObjectType) = objectType == ZoekObjectType.DOCUMENT

    @Suppress("LongMethod")
    private fun convert(
        informatieobject: EnkelvoudigInformatieObject,
        zaak: Zaak,
        gekoppeldeZaakInformatieobject: ZaakInformatieObject,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens
    ): DocumentZoekObject {
        val zaaktype = ztcClientService.readZaaktype(zaak.zaaktype)
        val informatieobjecttype = ztcClientService.readInformatieobjecttype(informatieobject.informatieobjecttype)
        val informatieobjectUUID = informatieobject.url.extractUuid()
        return DocumentZoekObject(
            id = informatieobjectUUID.toString(),
            type = ZoekObjectType.DOCUMENT.name
        ).apply {
            identificatie = informatieobject.identificatie
            titel = informatieobject.titel
            beschrijving = informatieobject.beschrijving
            zaaktypeOmschrijving = zaaktype.omschrijving
            zaaktypeUuid = zaaktype.url.extractUuid().toString()
            zaaktypeIdentificatie = zaaktype.identificatie
            zaakIdentificatie = zaak.identificatie
            zaakUuid = zaak.uuid.toString()
            zaakAutorisatieGegevens(zaak.uuid).let { gegevens ->
                this.isZaakspecifiekGeautoriseerd = gegevens.isZaakspecifiekGeautoriseerd
                zaakGeautoriseerdeMedewerkers = if (gegevens.isZaakspecifiekGeautoriseerd) {
                    gegevens.geautoriseerdeMedewerkers
                } else {
                    emptyList()
                }
            }
            gekoppeldeZaakInformatieobject.aardRelatieWeergave?.let { zaakRelatie = it.toString() }
            isZaakAfgehandeld = !zaak.isOpen()
            creatiedatum = informatieobject.creatiedatum.toDate()
            registratiedatum = Date.from(informatieobject.beginRegistratie.toInstant())
            ontvangstdatum = informatieobject.ontvangstdatum?.toDate()
            verzenddatum = informatieobject.verzenddatum?.toDate()
            // we use the name of this enum in the search index
            vertrouwelijkheidaanduiding = informatieobject.vertrouwelijkheidaanduiding.name
            auteur = informatieobject.auteur
            informatieobject.status?.let(::setStatus)
            formaat = informatieobject.formaat
            versie = informatieobject.versie.toLong()
            bestandsnaam = informatieobject.bestandsnaam
            bestandsomvang = informatieobject.bestandsomvang?.toLong() ?: 0
            documentType = informatieobjecttype.omschrijving
            informatieobject.ondertekening?.let { ondertekening ->
                ondertekening.soort?.let {
                    ondertekeningSoort = it.toString()
                }
                ondertekeningDatum = ondertekening.datum.toDate()
                setIndicatie(DocumentIndicatie.ONDERTEKEND, true)
            }
            setIndicatie(DocumentIndicatie.VERGRENDELD, informatieobject.locked)
            // indicatieGebruiksRecht may be `null` according to the ZGW API specification,
            // where a null value indicates that it is not known yet
            informatieobject.indicatieGebruiksrecht?.let {
                setIndicatie(DocumentIndicatie.GEBRUIKSRECHT, it)
            }
            setIndicatie(
                DocumentIndicatie.BESLUIT,
                brcClientService.isInformatieObjectGekoppeldAanBesluit(informatieobject.url)
            )
            setIndicatie(DocumentIndicatie.VERZONDEN, informatieobject.verzenddatum != null)
            if (informatieobject.locked) {
                enkelvoudigInformatieObjectLockService.readLock(informatieobjectUUID).username?.let {
                    vergrendeldDoorGebruikersnaam = it
                    vergrendeldDoorNaam = identityService.readUser(
                        username = it,
                        context = IdentityLookupContext(
                            source = IdentityLookupSource.INFORMATIEOBJECT_LOCK,
                            informatieobjectIdentificatie = informatieobject.identificatie
                        )
                    ).getFullName()
                }
            }
        }
    }
}
