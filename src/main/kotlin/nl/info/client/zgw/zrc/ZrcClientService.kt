/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.json.bind.JsonbException
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.ProcessingException
import nl.info.client.zgw.drc.model.generated.EnkelvoudigInformatieObject
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.shared.model.audit.ZrcAuditTrailRegel
import nl.info.client.zgw.util.ZgwClientHeadersFactory
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.util.validateZgwApiUri
import nl.info.client.zgw.zrc.exception.ZaakGeometrieNotSupportedException
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.RolListParameters
import nl.info.client.zgw.zrc.model.ZaakInformatieobjectListParameters
import nl.info.client.zgw.zrc.model.ZaakListParameters
import nl.info.client.zgw.zrc.model.ZaakUuid
import nl.info.client.zgw.zrc.model.ZaakWithEigenschappen
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import nl.info.client.zgw.zrc.model.generated.Resultaat
import nl.info.client.zgw.zrc.model.generated.Status
import nl.info.client.zgw.zrc.model.generated.StatusSub
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakAfsluiten
import nl.info.client.zgw.zrc.model.generated.ZaakBijwerken
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObjectRequest
import nl.info.client.zgw.zrc.model.generated.ZaakZoekRequest
import nl.info.client.zgw.zrc.model.zaakobjecten.Zaakobject
import nl.info.client.zgw.zrc.model.zaakobjecten.ZaakobjectListParameters
import nl.info.client.zgw.zrc.model.zaakobjecten.ZaakobjectRequest
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.rest.client.inject.RestClient
import java.net.URI
import java.util.UUID

@ApplicationScoped
@NoArgConstructor
@AllOpen
@Suppress("TooManyFunctions")
class ZrcClientService @Inject constructor(
    @RestClient
    private val zrcClient: ZrcClient,

    private val zgwClientHeadersFactory: ZgwClientHeadersFactory,

    private val configurationService: ConfigurationService
) {
    fun createRol(rol: Rol<*>) = createRol(rol, null)

    fun createRol(rol: Rol<*>, auditExplanation: String?): Rol<*> =
        zgwClientHeadersFactory.withAuditExplanation(auditExplanation) { zrcClient.rolCreate(rol) }

    fun deleteRol(rol: Rol<*>, auditExplanation: String?) {
        zgwClientHeadersFactory.withAuditExplanation(auditExplanation) {
            zrcClient.rolDelete(checkNotNull(rol.uuid) { "A rol without a UUID cannot be deleted" })
        }
    }

    fun createZaakobject(zaakobject: ZaakobjectRequest): Zaakobject =
        zrcClient.zaakobjectCreate(zaakobject)

    fun deleteZaakobject(zaakobject: Zaakobject, toelichting: String?) {
        zgwClientHeadersFactory.withAuditExplanation(toelichting) { zrcClient.zaakobjectDelete(zaakobject.uuid) }
    }

    fun readZaakobject(zaakobjectUUID: UUID): Zaakobject = zrcClient.zaakobjectRead(zaakobjectUUID)

    fun createZaakInformatieobject(
        zaakInformatieObjectRequest: ZaakInformatieObjectRequest,
        toelichting: String? = null
    ): ZaakInformatieObject {
        return zgwClientHeadersFactory.withAuditExplanation(toelichting) {
            zrcClient.zaakinformatieobjectCreate(zaakInformatieObjectRequest)
        }
    }

    fun deleteZaakInformatieobject(
        zaakInformatieobjectUuid: UUID,
        toelichting: String?,
        toelichtingPrefix: String
    ) {
        val fullToelichting = toelichting?.let { "$toelichtingPrefix: $it" } ?: toelichtingPrefix
        zgwClientHeadersFactory.withAuditExplanation(fullToelichting) {
            zrcClient.zaakinformatieobjectDelete(zaakInformatieobjectUuid)
        }
    }

    fun readZaak(zaakUUID: UUID): Zaak =
        translatingUnsupportedZaakgeometrie(
            fn = { zrcClient.zaakRead(zaakUUID) },
            buildMessage = { unsupportedZaakgeometrieMessage(zaakUUID.toString()) }
        )

    fun readZaak(zaakURI: URI): Zaak {
        validateZgwApiUri(zaakURI, configurationService.readZgwApiClientMpRestUrl())
        return readZaak(zaakURI.extractUuid())
    }

    fun readZaakinformatieobject(zaakinformatieobjectUUID: UUID): ZaakInformatieObject =
        zrcClient.zaakinformatieobjectRead(zaakinformatieobjectUUID)

    fun updateRol(zaak: Zaak, rol: Rol<*>, toelichting: String?) {
        val current = listRollen(zaak)
        current
            .filter { it.equalBetrokkeneRol(rol) && it != rol }
            .forEach { deleteRol(it, toelichting) }
        if (current.none { it == rol }) {
            createRol(rol, toelichting)
        }
    }

    fun readRol(rolURI: URI): Rol<*> {
        validateZgwApiUri(rolURI, configurationService.readZgwApiClientMpRestUrl())
        return readRol(rolURI.extractUuid())
    }

    fun readRol(rolUUID: UUID): Rol<*> = zrcClient.rolRead(rolUUID)

    fun readResultaat(resultaatURI: URI): Resultaat {
        validateZgwApiUri(resultaatURI, configurationService.readZgwApiClientMpRestUrl())
        return zrcClient.resultaatRead(resultaatURI.extractUuid())
    }

    fun readStatus(statusURI: URI): Status {
        validateZgwApiUri(statusURI, configurationService.readZgwApiClientMpRestUrl())
        return zrcClient.statusRead(statusURI.extractUuid())
    }

    fun listZaakobjecten(zaakobjectListParameters: ZaakobjectListParameters): Results<Zaakobject> =
        zrcClient.zaakobjectList(zaakobjectListParameters)

    fun patchZaak(zaakUUID: UUID, zaak: Zaak, explanation: String?): Zaak =
        zgwClientHeadersFactory.withAuditExplanation(explanation) { patchZaak(zaakUUID, zaak) }

    fun patchZaak(zaakUUID: UUID, zaak: Zaak): Zaak = zrcClient.zaakPartialUpdate(zaakUUID, zaak)

    fun listZaken(filter: ZaakListParameters): Results<Zaak> =
        translatingUnsupportedZaakgeometrie(
            fn = { zrcClient.zaakList(filter) },
            buildMessage = { unsupportedZaakgeometrieInListMessage(filter) }
        )

    fun listZakenUuids(filter: ZaakListParameters): Results<ZaakUuid> = zrcClient.zaakListUuids(filter)

    fun listZakenWithRelations(filter: ZaakListParameters): Results<ZaakWithRelations> =
        zrcClient.zaakListWithRelations(filter)

    /**
     * Reads at most one page (100) of zaken in one call. A zaak that does not exist is absent from the result.
     */
    fun searchZakenWithEigenschappen(zaakUUIDs: List<UUID>): List<ZaakWithEigenschappen> =
        zrcClient.zaakSearchWithEigenschappen(
            ZaakZoekRequest().uuidIn(zaakUUIDs).expand(listOf(ZaakZoekRequest.ExpandEnum.EIGENSCHAPPEN))
        ).results()

    fun listZaakinformatieobjecten(filter: ZaakInformatieobjectListParameters): List<ZaakInformatieObject> =
        zrcClient.zaakinformatieobjectList(filter)

    fun listZaakinformatieobjecten(zaak: Zaak): List<ZaakInformatieObject> =
        listZaakinformatieobjecten(
            ZaakInformatieobjectListParameters().apply {
                this.zaak = zaak.url
            }
        )

    fun listZaakinformatieobjecten(informatieobject: EnkelvoudigInformatieObject): List<ZaakInformatieObject> =
        listZaakinformatieobjecten(
            ZaakInformatieobjectListParameters().apply {
                this.informatieobject = informatieobject.getUrl()
            }
        )

    fun listRollen(filter: RolListParameters): Results<Rol<*>> = zrcClient.rolList(filter)

    fun listRollen(zaak: Zaak): List<Rol<*>> =
        zrcClient.rolList(RolListParameters(zaak.url)).results()

    fun readZaakByID(identificatie: String): Zaak {
        val zaakResults = listZaken(ZaakListParameters().apply { this.identificatie = identificatie })
        require(zaakResults.count() <= 1) {
            "Meerdere zaken met identificatie '$identificatie' gevonden"
        }
        return zaakResults.results().firstOrNull()
            ?: throw NotFoundException("Zaak met identificatie '$identificatie' niet gevonden")
    }

    fun verplaatsInformatieobject(
        informatieobject: EnkelvoudigInformatieObject,
        oudeZaak: Zaak,
        nieuweZaak: Zaak
    ) {
        val parameters = ZaakInformatieobjectListParameters().apply {
            this.informatieobject = informatieobject.getUrl()
            this.zaak = oudeZaak.url
        }
        val zaakInformatieobjecten = listZaakinformatieobjecten(parameters)
        require(zaakInformatieobjecten.isNotEmpty()) {
            "Geen ZaakInformatieobject gevonden voor Zaak: '${oudeZaak.identificatie}' " +
                "en InformatieObject: '${informatieobject.getInhoud().extractUuid()}'"
        }
        val oudeZaakInformatieobject = zaakInformatieobjecten.first()
        val nieuweZaakInformatieObjectRequest = ZaakInformatieObjectRequest().apply {
            this.informatieobject = informatieobject.getUrl()
            this.zaak = nieuweZaak.url
            titel = oudeZaakInformatieobject.titel
            beschrijving = oudeZaakInformatieobject.beschrijving
        }

        val toelichting = "${oudeZaak.identificatie} -> ${nieuweZaak.identificatie}"
        createZaakInformatieobject(nieuweZaakInformatieObjectRequest, toelichting)
        deleteZaakInformatieobject(oudeZaakInformatieobject.uuid, toelichting, "Verplaatst")
    }

    fun koppelInformatieobject(
        enkelvoudigInformatieObject: EnkelvoudigInformatieObject,
        targetZaak: Zaak,
        description: String?
    ) {
        listZaakinformatieobjecten(enkelvoudigInformatieObject).firstOrNull()?.let {
            throw IllegalStateException("Informatieobject is reeds gekoppeld aan zaak '${it.zaak.extractUuid()}'")
        }
        val nieuweZaakInformatieObjectRequest = ZaakInformatieObjectRequest().apply {
            informatieobject = enkelvoudigInformatieObject.getUrl()
            zaak = targetZaak.url
            titel = enkelvoudigInformatieObject.getTitel()
            beschrijving = enkelvoudigInformatieObject.getBeschrijving()
        }
        createZaakInformatieobject(nieuweZaakInformatieObjectRequest, description)
    }

    fun listAuditTrail(zaakUUID: UUID): List<ZrcAuditTrailRegel> =
        zrcClient.listAuditTrail(zaakUUID)

    fun closeCase(zaakUUID: UUID, zaakAfsluiten: ZaakAfsluiten): ZaakAfsluiten =
        zrcClient.zaakAfsluiten(zaakUUID, zaakAfsluiten)

    fun deleteResultaat(resultaatUUID: UUID) = zrcClient.resultaatDelete(resultaatUUID)

    fun createZaak(zaak: Zaak): Zaak =
        zgwClientHeadersFactory.withAuditExplanation(zaak.toelichting) { zrcClient.zaakCreate(zaak) }

    fun createStatus(zaakUuid: UUID, status: StatusSub): StatusSub {
        val zaakBijwerken = ZaakBijwerken().apply {
            this.status = status
        }
        return zgwClientHeadersFactory.withAuditExplanation(status.statustoelichting) {
            zrcClient.zaakBijwerken(zaakUuid, zaakBijwerken).status
        }
    }

    fun createEigenschap(zaakUUID: UUID, zaakEigenschap: ZaakEigenschap, reden: String? = null): ZaakEigenschap =
        zgwClientHeadersFactory.withAuditExplanation(reden) {
            zrcClient.zaakeigenschapCreate(zaakUUID, zaakEigenschap)
        }

    fun listZaakeigenschappen(zaakUUID: UUID): List<ZaakEigenschap> = zrcClient.zaakeigenschapList(zaakUUID)

    fun readZaakeigenschap(zaakUUID: UUID, zaakeigenschapUUID: UUID): ZaakEigenschap =
        zrcClient.zaakeigenschapRead(zaakUUID, zaakeigenschapUUID)

    fun updateZaakeigenschap(
        zaakUUID: UUID,
        uuid: UUID,
        zaakEigenschap: ZaakEigenschap
    ): ZaakEigenschap = zrcClient.zaakEigenschapUpdate(zaakUUID, uuid, zaakEigenschap)

    fun deleteZaakeigenschap(zaakUUID: UUID, zaakeigenschapUUID: UUID, auditExplanation: String) {
        zgwClientHeadersFactory.withAuditExplanation(auditExplanation) {
            zrcClient.zaakeigenschapDelete(zaakUUID, zaakeigenschapUUID)
        }
    }

    /**
     * A non-`Point` `zaakgeometrie` (e.g. a `Polygon`) fails JSON-B deserialization before the
     * response reaches this class, since `GeoJSONGeometry.coordinates` only models a flat point
     * coordinate pair: JSON-B expects a `BigDecimal` at every position of `coordinates` and instead
     * encounters a nested array, which Yasson reports as "Incorrect position for processing type:
     * class java.math.BigDecimal". A malformed but still flat `Point` (e.g. a coordinate that isn't
     * a number) fails deserialization too, but with a different message, since the parser position
     * itself is still the expected one. Any other [ProcessingException] is rethrown unchanged.
     */
    private fun <T> translatingUnsupportedZaakgeometrie(fn: () -> T, buildMessage: () -> String): T =
        try {
            fn()
        } catch (processingException: ProcessingException) {
            extractUnsupportedZaakgeometrieCause(processingException)?.let {
                throw ZaakGeometrieNotSupportedException(buildMessage(), processingException)
            }
            throw processingException
        }

    private fun extractUnsupportedZaakgeometrieCause(processingException: ProcessingException): JsonbException? =
        generateSequence(processingException as Throwable) { it.cause }
            .filterIsInstance<JsonbException>()
            .firstOrNull { it.indicatesUnsupportedZaakgeometrieCoordinates() }

    private fun JsonbException.indicatesUnsupportedZaakgeometrieCoordinates(): Boolean {
        val exceptionMessage = message ?: return false
        return exceptionMessage.contains("'zaakgeometrie'") &&
            exceptionMessage.contains("'coordinates'") &&
            exceptionMessage.contains("Incorrect position for processing type: class java.math.BigDecimal")
    }

    private fun unsupportedZaakgeometrieMessage(zaakIdentification: String) =
        "Zaak '$zaakIdentification' has an unsupported zaakgeometrie type. Only 'Point' zaakgeometrie is supported."

    /**
     * `zaakList` has no single zaak to name: the filter can match many zaken (e.g. the zaak
     * warnings list, which filters by assignee rather than `identificatie`), and JSON-B fails on
     * the whole page before any single result is known. When the filter itself does not pin down
     * one zaak, re-fetch the matching UUIDs (a response shape that never includes `zaakgeometrie`,
     * so it cannot fail the same way) and read each one individually to find the offender.
     */
    private fun unsupportedZaakgeometrieInListMessage(filter: ZaakListParameters): String =
        (filter.identificatie ?: findUuidOfZaakWithUnsupportedZaakgeometrie(filter)?.toString())
            ?.let { unsupportedZaakgeometrieMessage(it) }
            ?: "One or more zaken matching the given filter have an unsupported zaakgeometrie type. " +
                "Only 'Point' zaakgeometrie is supported."

    private fun findUuidOfZaakWithUnsupportedZaakgeometrie(filter: ZaakListParameters): UUID? =
        zrcClient.zaakListUuids(filter).results().firstOrNull { zaakUuid ->
            try {
                zrcClient.zaakRead(zaakUuid.uuid)
                false
            } catch (processingException: ProcessingException) {
                extractUnsupportedZaakgeometrieCause(processingException) != null
            }
        }?.uuid
}
