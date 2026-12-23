/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.converter

import jakarta.inject.Inject
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.zaakobjecten.Zaakobject
import nl.info.client.zgw.zrc.model.zaakobjecten.ZaakobjectListParameters
import nl.info.client.zgw.zrc.util.isDeelzaak
import nl.info.client.zgw.zrc.util.isHeropend
import nl.info.client.zgw.zrc.util.isHoofdzaak
import nl.info.client.zgw.zrc.util.isOpen
import nl.info.client.zgw.zrc.util.isOpgeschort
import nl.info.client.zgw.zrc.util.isVerlengd
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.identity.IdentityService
import nl.info.zac.identity.model.Group
import nl.info.zac.identity.model.User
import nl.info.zac.identity.model.getFullName
import nl.info.zac.search.ReindexCache
import nl.info.zac.search.ReindexSupportService
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.search.model.ZaakIndicatie
import nl.info.zac.search.model.zoekobject.ZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.search.model.zoekobject.toBetrokkeneIdentification
import nl.info.zac.search.model.zoekobject.toSolrFormatting
import nl.info.zac.time.toDate
import java.util.Date
import java.util.UUID

class ZaakZoekObjectConverter @Inject constructor(
    private val zrcClientService: ZrcClientService,
    private val ztcClientService: ZtcClientService,
    private val zgwApiService: ZgwApiService,
    private val identityService: IdentityService,
    private val flowableTaskService: FlowableTaskService,
    private val reindexSupportService: ReindexSupportService
) : ZoekObjectConverter<ZaakZoekObject> {

    override fun convert(id: String): ZaakZoekObject =
        zrcClientService.readZaak(UUID.fromString(id)).let { zaak ->
            convert(zaak = zaak, zaakAutorisatieGegevens = { reindexSupportService.zaakAutorisatieGegevens(zaak) })
        }

    /**
     * Converts [id], looking up the zaak-level data through [zaakAutorisatieGegevens] instead of always
     * deriving it directly. Used by [nl.info.zac.search.IndexingService] to memoize that lookup per zaak
     * UUID across the taken of one zaak.
     */
    override fun convert(
        id: String,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        reindexCache: ReindexCache?
    ): ZaakZoekObject {
        val zaak = zrcClientService.readZaak(UUID.fromString(id))
        return convert(zaak = zaak, zaakAutorisatieGegevens = zaakAutorisatieGegevens, reindexCache = reindexCache)
    }

    override fun supports(objectType: ZoekObjectType) = objectType == ZoekObjectType.ZAAK

    /**
     * Converts [zaak], reading its relations one by one unless the caller already has them as [zaakWithRelations].
     */
    @Suppress("LongMethod")
    fun convert(
        zaak: Zaak,
        zaakAutorisatieGegevens: (UUID) -> ZaakAutorisatieGegevens,
        zaakWithRelations: ZaakWithRelations? = null,
        reindexCache: ReindexCache? = null
    ): ZaakZoekObject {
        val roles = zaakWithRelations?.rollen ?: zrcClientService.listRollen(zaak)
        val zaaktype = ztcClientService.readZaaktype(zaak.zaaktype)
        val zaakZoekObject = ZaakZoekObject(
            id = zaak.uuid.toString(),
            type = ZoekObjectType.ZAAK.name,
            identificatie = zaak.identificatie,
            zaaktypeIdentificatie = zaaktype.identificatie,
            zaaktypeOmschrijving = zaaktype.omschrijving,
            zaaktypeUuid = zaaktype.url.extractUuid().toString()
        ).apply {
            zaakAutorisatieGegevens(zaak.uuid).let { gegevens ->
                this.isZaakspecifiekGeautoriseerd = gegevens.isZaakspecifiekGeautoriseerd
                zaakGeautoriseerdeMedewerkers = if (gegevens.isZaakspecifiekGeautoriseerd) {
                    gegevens.geautoriseerdeMedewerkers
                } else {
                    emptyList()
                }
            }
            omschrijving = zaak.omschrijving
            toelichting = zaak.toelichting
            registratiedatum = zaak.registratiedatum?.toDate()
            startdatum = zaak.startdatum?.toDate()
            einddatumGepland = zaak.einddatumGepland?.toDate()
            einddatum = zaak.einddatum?.toDate()
            uiterlijkeEinddatumAfdoening = zaak.uiterlijkeEinddatumAfdoening?.toDate()
            publicatiedatum = zaak.publicatiedatum?.toDate()
            // we use the name of this enum in the search index
            vertrouwelijkheidaanduiding = zaak.vertrouwelijkheidaanduiding.name
            isAfgehandeld = !zaak.isOpen()
            zgwApiService.findInitiatorRoleForZaak(zaak, roles)?.also(::setInitiator)
            // locatie is not yet supported
            locatie = null
            communicatiekanaal = zaak.communicatiekanaalNaam
            archiefActiedatum = zaak.archiefactiedatum?.toDate()
            if (zaak.isVerlengd()) {
                setIndicatie(ZaakIndicatie.VERLENGD, true)
                duurVerlenging = zaak.verlenging.duur
                redenVerlenging = zaak.verlenging.reden
            }
            if (zaak.isOpgeschort()) {
                redenOpschorting = zaak.opschorting.reden
                setIndicatie(ZaakIndicatie.OPSCHORTING, true)
            }
            // we use the name of this enum in the search index (i.e., capitalized)
            zaak.archiefnominatie?.let { archiefNominatie = it.name }
            setIndicatie(ZaakIndicatie.DEELZAAK, zaak.isDeelzaak())
            setIndicatie(ZaakIndicatie.HOOFDZAAK, zaak.isHoofdzaak())
        }
        addBetrokkenen(roles, zaakZoekObject)
        findGroup(zaak, roles, reindexCache)?.let {
            zaakZoekObject.groepID = it.name
            zaakZoekObject.groepNaam = it.description
        }
        findBehandelaar(zaak, roles, reindexCache)?.let {
            zaakZoekObject.behandelaarNaam = it.getFullName()
            zaakZoekObject.behandelaarGebruikersnaam = it.username
            zaakZoekObject.isToegekend = true
        }
        addStatus(zaak, zaakWithRelations, zaakZoekObject)
        zaakZoekObject.aantalOpenstaandeTaken = flowableTaskService.countOpenTasksForZaak(zaak.uuid)
        addResultaat(zaak, zaakWithRelations, zaakZoekObject)
        zaakZoekObject.bagObjectIDs = (zaakWithRelations?.zaakobjecten ?: listZaakobjecten(zaak)).toBagObjectIDs()
        return zaakZoekObject
    }

    private fun addBetrokkenen(roles: List<Rol<*>>, zaakZoekObject: ZaakZoekObject) {
        for (role in roles) {
            // It is possible for a role in the ZGW zaakregister to not have an identification number.
            // This can happen when a rol for some reason no longer has an underlying 'identity' object (like a Natuurlijk Persoon etc.).
            // In this case, we treat the rol as an empty 'orphaned' role and ignore it here.
            role.toBetrokkeneIdentification()?.run {
                zaakZoekObject.addBetrokkene(
                    rol = role.omschrijving,
                    identificatie = this.toSolrFormatting()
                )
            }
        }
    }

    private fun addStatus(zaak: Zaak, zaakWithRelations: ZaakWithRelations?, zaakZoekObject: ZaakZoekObject) {
        zaak.status?.let {
            val status = zaakWithRelations?.status ?: zrcClientService.readStatus(it)
            zaakZoekObject.statusToelichting = status.statustoelichting
            zaakZoekObject.statusDatumGezet = Date.from(status.datumStatusGezet.toInstant())
            val statustype = ztcClientService.readStatustype(status.statustype)
            zaakZoekObject.statustypeOmschrijving = statustype.omschrijving
            zaakZoekObject.isStatusEindstatus = statustype.isEindstatus
            zaakZoekObject.setIndicatie(ZaakIndicatie.HEROPEND, statustype.isHeropend())
        }
    }

    private fun addResultaat(zaak: Zaak, zaakWithRelations: ZaakWithRelations?, zaakZoekObject: ZaakZoekObject) {
        zaak.resultaat?.let { zaakResultaat ->
            (zaakWithRelations?.resultaat ?: zrcClientService.readResultaat(zaakResultaat)).let { resultaat ->
                ztcClientService.readResultaattype(resultaat.resultaattype).let { resultaattype ->
                    zaakZoekObject.resultaattypeOmschrijving = resultaattype.omschrijving
                    zaakZoekObject.resultaatToelichting = resultaat.toelichting
                }
            }
        }
    }

    private fun findBehandelaar(zaak: Zaak, roles: List<Rol<*>>, reindexCache: ReindexCache?): User? =
        zgwApiService.findBehandelaarMedewerkerRoleForZaak(zaak, roles)
            ?.betrokkeneIdentificatie
            ?.identificatie
            ?.let { username ->
                reindexCache?.readUser(username) { identityService.readUser(username) } ?: identityService.readUser(username)
            }

    private fun findGroup(zaak: Zaak, roles: List<Rol<*>>, reindexCache: ReindexCache?): Group? =
        zgwApiService.findGroepForZaak(zaak, roles)
            ?.betrokkeneIdentificatie
            ?.identificatie
            ?.let { groupId ->
                reindexCache?.readGroup(groupId) { identityService.readGroup(groupId) } ?: identityService.readGroup(groupId)
            }

    private fun listZaakobjecten(zaak: Zaak) =
        zrcClientService.listZaakobjecten(ZaakobjectListParameters().apply { this.zaak = zaak.url }).results()

    private fun List<Zaakobject>.toBagObjectIDs() = filter { it.isBagObject }.mapNotNull { it.waarde }
}
