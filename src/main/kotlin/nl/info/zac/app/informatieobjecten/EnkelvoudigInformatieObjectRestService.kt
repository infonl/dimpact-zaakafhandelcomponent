/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.informatieobjecten

import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.validation.Valid
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.DELETE
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.Context
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.core.StreamingOutput
import jakarta.ws.rs.core.UriInfo
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.generated.EnkelvoudigInformatieObject
import nl.info.client.zgw.drc.model.generated.StatusEnum
import nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.zrc.model.zaakUUID
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.extensions.isNuGeldig
import nl.info.zac.app.informatieobjecten.converter.RestInformatieobjectConverter
import nl.info.zac.app.informatieobjecten.converter.RestInformatieobjecttypeConverter
import nl.info.zac.app.informatieobjecten.model.RestDocumentVerplaatsGegevens
import nl.info.zac.app.informatieobjecten.model.RestDocumentVerwijderenGegevens
import nl.info.zac.app.informatieobjecten.model.RestDocumentVerzendGegevens
import nl.info.zac.app.informatieobjecten.model.RestEnkelvoudigInformatieFileUpload
import nl.info.zac.app.informatieobjecten.model.RestEnkelvoudigInformatieObjectVersieGegevens
import nl.info.zac.app.informatieobjecten.model.RestEnkelvoudigInformatieobject
import nl.info.zac.app.informatieobjecten.model.RestGekoppeldeZaakEnkelvoudigInformatieObject
import nl.info.zac.app.informatieobjecten.model.RestInformatieobjectZoekParameters
import nl.info.zac.app.informatieobjecten.model.RestInformatieobjecttype
import nl.info.zac.app.informatieobjecten.model.RestZaakInformatieobject
import nl.info.zac.app.informatieobjecten.model.toRestInformatieobjecttype
import nl.info.zac.app.log.DocumentLinkedToMultipleZaken
import nl.info.zac.app.policy.model.toRestZaakRechten
import nl.info.zac.app.zaak.model.toRestZaakStatus
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.document.content.DocumentContent
import nl.info.zac.document.content.DocumentContentReader
import nl.info.zac.document.detacheddocument.DetachedDocumentService
import nl.info.zac.document.inboxdocument.InboxDocumentService
import nl.info.zac.enkelvoudiginformatieobject.EnkelvoudigInformatieObjectLockService
import nl.info.zac.enkelvoudiginformatieobject.EnkelvoudigInformatieObjectUpdateService
import nl.info.zac.event.EventingService
import nl.info.zac.event.Opcode
import nl.info.zac.exception.ErrorCode.ERROR_CODE_DOCUMENT_UPLOAD_INVALID
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.history.converter.ZaakHistoryLineConverter
import nl.info.zac.history.model.HistoryLine
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.NotificationEchoCorrelation
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.assertPolicy
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.event.ScreenEventId
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.util.AllOpen
import nl.info.zac.util.MediaTypes
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.webdav.WebdavHelper
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.model.RelatieType
import nl.info.zac.zaak.readZaakAutorisatieGegevens
import org.jboss.resteasy.annotations.providers.multipart.MultipartForm
import java.io.IOException
import java.net.URI
import java.util.UUID

@Singleton
@Path("informatieobjecten")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@NoArgConstructor
@AllOpen
@Suppress("TooManyFunctions", "LargeClass", "LongParameterList", "TooGenericExceptionThrown")
class EnkelvoudigInformatieObjectRestService @Inject constructor(
    private val drcClientService: DrcClientService,
    private val ztcClientService: ZtcClientService,
    private val zrcClientService: ZrcClientService,
    private val zgwApiService: ZgwApiService,
    private val detachedDocumentService: DetachedDocumentService,
    private val inboxDocumentService: InboxDocumentService,
    private val enkelvoudigInformatieObjectLockService: EnkelvoudigInformatieObjectLockService,
    private val eventingService: EventingService,
    private val restInformatieobjectConverter: RestInformatieobjectConverter,
    private val restInformatieobjecttypeConverter: RestInformatieobjecttypeConverter,
    private val zaakHistoryLineConverter: ZaakHistoryLineConverter,
    private val loggedInUserInstance: Instance<LoggedInUser>,
    private val webdavHelper: WebdavHelper,
    private val policyService: PolicyService,
    private val enkelvoudigInformatieObjectDownloadService: EnkelvoudigInformatieObjectDownloadService,
    private val enkelvoudigInformatieObjectUpdateService: EnkelvoudigInformatieObjectUpdateService,
    private val enkelvoudigInformatieObjectConvertService: EnkelvoudigInformatieObjectConvertService,
    private val documentContentReader: DocumentContentReader,
    private val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,
    private val notificationEchoCorrelation: NotificationEchoCorrelation,
) {
    companion object {
        private val LOG = ZacLogger.getLogger(EnkelvoudigInformatieObjectRestService::class)
    }

    @GET
    @Path("informatieobject/{uuid}")
    fun readEnkelvoudigInformatieobject(
        @PathParam("uuid") uuid: UUID
    ): RestEnkelvoudigInformatieobject =
        uuid
            .let(drcClientService::readEnkelvoudigInformatieobject)
            .let { enkelvoudigInformatieObject ->
                findZaakForDocument(enkelvoudigInformatieObject).let { zaak ->
                    val documentRechten = policyService.readDocumentRechten(enkelvoudigInformatieObject, zaak)
                    assertPolicy(documentRechten.canLezen)
                    restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(
                        enkelvoudigInformatieObject,
                        zaak,
                        documentRechten
                    )
                }
            }

    @GET
    @Path("informatieobject/versie/{uuid}/{version}")
    fun readEnkelvoudigInformatieobjectVersion(
        @PathParam("uuid") uuid: UUID,
        @PathParam("version") version: Int
    ): RestEnkelvoudigInformatieobject =
        uuid
            .let(drcClientService::readEnkelvoudigInformatieobject)
            .let { currentVersion ->
                val zaak = findZaakForDocument(currentVersion)
                val documentRechten = policyService.readDocumentRechten(currentVersion, zaak)
                assertPolicy(documentRechten.canLezen)
                when {
                    version < currentVersion.versie -> restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(
                        drcClientService.readEnkelvoudigInformatieobjectVersie(uuid, version),
                        zaak
                    )
                    else -> restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(currentVersion, zaak, documentRechten)
                }
            }

    /**
     * A document can be linked to more than one zaak, while the document rights are determined by a single zaak.
     * The first linked zaak is used, in the order in which the Zaken API returns them.
     */
    private fun findZaakForDocument(enkelvoudigInformatieObject: EnkelvoudigInformatieObject): Zaak? =
        zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieObject)
            .also { zaakInformatieobjecten ->
                if (zaakInformatieobjecten.size > 1) {
                    LOG.warning(
                        DocumentLinkedToMultipleZaken(
                            informatieobjectUuid = enkelvoudigInformatieObject.url.extractUuid(),
                            zaakCount = zaakInformatieobjecten.size,
                            zaakUuid = zaakInformatieobjecten[0].zaakUUID
                        )
                    )
                }
            }
            .firstOrNull()
            ?.let { zrcClientService.readZaak(it.zaakUUID) }

    @PUT
    @Path("informatieobjectenList")
    fun listEnkelvoudigInformatieobjecten(
        zoekParameters: RestInformatieobjectZoekParameters
    ): List<RestEnkelvoudigInformatieobject> {
        val zaak = zoekParameters.zaakUUID?.let { zrcClientService.readZaak(it) }
        return zoekParameters.informatieobjectUUIDs?.let {
            restInformatieobjectConverter.convertUUIDsToREST(it, zaak)
        } ?: run {
            checkNotNull(zaak) { "Zoekparameters hebben geen waarde" }
            val zaakAutorisatieGegevens = zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(zrcClientService, zaak)
            assertPolicy(
                policyService.readZaakRechten(
                    zaak = zaak,
                    loggedInUser = loggedInUserInstance.get(),
                    zaakAutorisatieGegevens = zaakAutorisatieGegevens
                ).canLezen
            )
            val enkelvoudigInformatieobjectenVoorZaak = listEnkelvoudigInformatieobjectenVoorZaak(zaak, zaakAutorisatieGegevens) +
                if (zoekParameters.shouldIncludeGekoppeldeZaakDocumenten) {
                    listGekoppeldeZaakInformatieObjectenVoorZaak(zaak)
                } else {
                    emptyList()
                }
            zoekParameters.besluittypeUUID?.let { besluittypeUuid ->
                val besluittype = ztcClientService.readBesluittype(besluittypeUuid)
                val compareList = besluittype.informatieobjecttypen.map { it.extractUuid() }
                enkelvoudigInformatieobjectenVoorZaak.filter { compareList.contains(it.informatieobjectTypeUUID) }
            } ?: enkelvoudigInformatieobjectenVoorZaak
        }
    }

    @GET
    @Path("informatieobjecten/zaak/{zaakUuid}/teVerzenden")
    fun listEnkelvoudigInformatieobjectenVoorVerzenden(
        @PathParam("zaakUuid") zaakUuid: UUID
    ): List<RestEnkelvoudigInformatieobject> {
        val zaak = zrcClientService.readZaak(zaakUuid)
        assertPolicy(policyService.readZaakRechten(zaak, loggedInUserInstance.get()).canLezen)
        return zrcClientService.listZaakinformatieobjecten(zaak)
            .map { it.informatieobject }
            .map(drcClientService::readEnkelvoudigInformatieobject)
            .filter(::isVerzendenToegestaan)
            .map { restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(it, zaak) }
    }

    @POST
    @Path("informatieobjecten/verzenden")
    fun sendDocument(restDocumentVerzendGegevens: RestDocumentVerzendGegevens) {
        val informatieobjecten = restDocumentVerzendGegevens.informatieobjecten
            .map(drcClientService::readEnkelvoudigInformatieobject)
        val zaak = zrcClientService.readZaak(restDocumentVerzendGegevens.zaakUuid)
        assertPolicy(policyService.readZaakRechten(zaak, loggedInUserInstance.get()).canWijzigen)
        informatieobjecten.forEach { assertPolicy(isVerzendenToegestaan(it)) }
        informatieobjecten.forEach {
            enkelvoudigInformatieObjectUpdateService.verzendEnkelvoudigInformatieObject(
                it.url.extractUuid(),
                restDocumentVerzendGegevens.verzenddatum,
                restDocumentVerzendGegevens.toelichting
            )
        }
    }

    @POST
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Path("informatieobject/{zaakUuid}/{documentReferenceId}")
    fun createEnkelvoudigInformatieobjectAndUploadFile(
        @PathParam("zaakUuid") zaakUuid: UUID,
        @PathParam("documentReferenceId") documentReferenceId: String,
        @QueryParam("taakObject") isTaakObject: Boolean,
        @Valid @MultipartForm restEnkelvoudigInformatieobject: RestEnkelvoudigInformatieobject
    ): RestEnkelvoudigInformatieobject {
        val zaak = zrcClientService.readZaak(zaakUuid)
        assertPolicy(policyService.readZaakRechten(zaak, loggedInUserInstance.get()).canToevoegenDocument)
        val enkelvoudigInformatieObjectCreateLockRequest =
            restInformatieobjectConverter.convertEnkelvoudigInformatieObject(restEnkelvoudigInformatieobject)
        return notificationEchoCorrelation.sendScreenEventsDirectly(
            screenEvents = setOf(ScreenEventType.ZAAK_INFORMATIEOBJECTEN.updated(zaak.uuid)),
            completed = { zaakInformatieobject ->
                setOf(
                    ScreenEvent(
                        Opcode.UPDATED,
                        ScreenEventType.ZAAK_INFORMATIEOBJECTEN,
                        ScreenEventId(zaak.uuid.toString(), zaakInformatieobject.url.extractUuid().toString())
                    )
                )
            }
        ) {
            restEnkelvoudigInformatieobject.useUploadedContent { content ->
                enkelvoudigInformatieObjectUpdateService.createZaakInformatieobjectForZaak(
                    zaak = zaak,
                    enkelvoudigInformatieObjectCreateLockRequest = enkelvoudigInformatieObjectCreateLockRequest,
                    taskId = if (isTaakObject) documentReferenceId else null,
                    content = content
                )
            }
        }.let(restInformatieobjectConverter::convertToRestEnkelvoudigInformatieobject)
    }

    @POST
    @Path("informatieobject/verplaats")
    fun verplaatsEnkelvoudigInformatieobject(documentVerplaatsGegevens: RestDocumentVerplaatsGegevens) {
        val enkelvoudigInformatieobjectUUID = documentVerplaatsGegevens.documentUUID
        val informatieobject = drcClientService.readEnkelvoudigInformatieobject(
            enkelvoudigInformatieobjectUUID
        )
        val targetZaak = zrcClientService.readZaakByID(documentVerplaatsGegevens.nieuweZaakID)
        assertPolicy(
            policyService.readDocumentRechten(informatieobject, targetZaak).canVerplaatsen &&
                policyService.readZaakRechten(targetZaak, loggedInUserInstance.get()).canWijzigen
        )
        val toelichting = "Verplaatst: ${documentVerplaatsGegevens.bron} -> ${targetZaak.identificatie}"
        when {
            documentVerplaatsGegevens.vanuitOntkoppeldeDocumenten() -> {
                detachedDocumentService.read(enkelvoudigInformatieobjectUUID)
                zrcClientService.koppelInformatieobject(informatieobject, targetZaak, toelichting)
                detachedDocumentService.deleteIfExists(enkelvoudigInformatieobjectUUID)
            }
            documentVerplaatsGegevens.vanuitInboxDocumenten() -> {
                val inboxDocument = inboxDocumentService.read(enkelvoudigInformatieobjectUUID)
                zrcClientService.koppelInformatieobject(informatieobject, targetZaak, toelichting)
                inboxDocument.id?.run(inboxDocumentService::deleteIfExists)
            }
            else -> zrcClientService.readZaakByID(documentVerplaatsGegevens.bron).let {
                zrcClientService.verplaatsInformatieobject(informatieobject, it, targetZaak)
            }
        }
    }

    @GET
    @Path("informatieobjecttypes/{zaakTypeUuid}")
    fun listInformatieobjecttypes(@PathParam("zaakTypeUuid") zaakTypeID: UUID): List<RestInformatieobjecttype> =
        ztcClientService.readZaaktype(zaakTypeID).let {
            restInformatieobjecttypeConverter.convertFromUris(it.informatieobjecttypen)
        }

    @GET
    @Path("informatieobjecttypes/zaak/{zaakUuid}")
    fun listInformatieobjecttypesForZaak(@PathParam("zaakUuid") zaakUUID: UUID): List<RestInformatieobjecttype> =
        zrcClientService.readZaak(zaakUUID).zaaktype
            .let { ztcClientService.readZaaktype(it).informatieobjecttypen }
            .map(ztcClientService::readInformatieobjecttype)
            .filter { it.isNuGeldig() }
            .map { it.toRestInformatieobjecttype() }

    @GET
    @Path("zaakinformatieobject/{uuid}/informatieobject")
    fun readEnkelvoudigInformatieobjectByZaakInformatieobjectUUID(
        @PathParam("uuid") uuid: UUID
    ): RestEnkelvoudigInformatieobject =
        zrcClientService.readZaakinformatieobject(uuid).informatieobject
            .let(drcClientService::readEnkelvoudigInformatieobject)
            .let(restInformatieobjectConverter::convertToRestEnkelvoudigInformatieobject)

    @GET
    @Path("informatieobject/{uuid}/zaakinformatieobjecten")
    fun listZaakInformatieobjecten(@PathParam("uuid") uuid: UUID): List<RestZaakInformatieobject> = uuid
        .let(drcClientService::readEnkelvoudigInformatieobject)
        .apply { assertPolicy(policyService.readDocumentRechten(this, findZaakForDocument(this)).canLezen) }
        .let(zrcClientService::listZaakinformatieobjecten)
        .map(::toRestZaakInformatieobject)

    @POST
    @Path("informatieobject/{uuid}/edit")
    fun editEnkelvoudigInformatieobjectInhoud(
        @PathParam("uuid") uuid: UUID,
        @QueryParam("zaak") zaakUUID: UUID,
        @Context uriInfo: UriInfo
    ): URI {
        assertPolicy(
            policyService.readDocumentRechten(
                drcClientService.readEnkelvoudigInformatieobject(uuid),
                zrcClientService.readZaak(zaakUUID)
            ).canWijzigen
        )
        return webdavHelper.createRedirectURL(uuid, uriInfo)
    }

    @DELETE
    @Path("/informatieobject/{uuid}")
    fun deleteEnkelvoudigInformatieObject(
        @PathParam("uuid") uuid: UUID,
        documentVerwijderenGegevens: RestDocumentVerwijderenGegevens
    ) {
        val enkelvoudigInformatieobject = drcClientService.readEnkelvoudigInformatieobject(uuid)
        val zaak = documentVerwijderenGegevens.zaakUuid?.let(zrcClientService::readZaak)
        assertPolicy(policyService.readDocumentRechten(enkelvoudigInformatieobject, zaak).canVerwijderen)
        val zaakUuid = documentVerwijderenGegevens.zaakUuid
        if (zaakUuid != null) {
            zgwApiService.removeEnkelvoudigInformatieObjectFromZaak(
                enkelvoudigInformatieobject = enkelvoudigInformatieobject,
                zaakUUID = zaakUuid,
                reason = documentVerwijderenGegevens.reden
            )
        } else {
            // the document is not linked to zaak
            // it may be a detached document, an inbox document, or neither
            // (i.e. just a document from Open Zaak which ZAC knows nothing about)
            // delete the detached document or inbox document records from ZAC, if they exist
            detachedDocumentService.deleteIfExists(uuid)
            inboxDocumentService.deleteIfExists(uuid)
            // also delete the actual document from the document registry
            drcClientService.deleteEnkelvoudigInformatieobject(uuid)
        }
    }

    @GET
    @Path("/informatieobject/{uuid}/{version}/download")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    fun readFileWithVersion(@PathParam("uuid") uuid: UUID, @PathParam("version") version: Int): Response =
        retrieveDocumentContent(uuid, version)

    @GET
    @Path("/informatieobject/{uuid}/download")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    fun readFile(@PathParam("uuid") uuid: UUID): Response = retrieveDocumentContent(uuid, null)

    @GET
    @Path("/informatieobject/{uuid}/{versie}/preview")
    fun preview(@PathParam("uuid") uuid: UUID, @PathParam("versie") version: Int?): Response {
        val enkelvoudigInformatieObject = drcClientService.readEnkelvoudigInformatieobject(uuid)
        assertPolicy(
            policyService.readDocumentRechten(
                enkelvoudigInformatieObject,
                findZaakForDocument(enkelvoudigInformatieObject)
            ).canLezen
        )
        val streamedDocument = readStreamedVersion(
            uuid = uuid,
            version = version,
            currentVersion = enkelvoudigInformatieObject
        )
        return Response.ok(streamDocumentContent(uuid = uuid, version = version))
            .header(
                "Content-Disposition",
                """inline; filename="${streamedDocument.bestandsnaam}""""
            )
            .header("Content-Type", streamedDocument.formaat)
            .header(HttpHeaders.CONTENT_LENGTH, streamedDocument.bestandsomvang)
            .build()
    }

    @POST
    @Path("/download/zip")
    @Produces("application/zip")
    fun readFilesAsZip(uuids: List<String?>): Response {
        val informatieobjecten = uuids
            .map(UUID::fromString)
            .map(drcClientService::readEnkelvoudigInformatieobject)
        informatieobjecten.forEach {
            assertPolicy(policyService.readDocumentRechten(it, findZaakForDocument(it)).canDownloaden)
        }
        return informatieobjecten
            .let(enkelvoudigInformatieObjectDownloadService::getZipStreamOutput)
            .let(Response::ok)
            .header("Content-Type", MediaTypes.Application.ZIP.mediaType)
            .build()
    }

    @GET
    @Path("informatieobject/{uuid}/huidigeversie")
    fun readHuidigeVersieInformatieObject(
        @PathParam("uuid") uuid: UUID
    ): RestEnkelvoudigInformatieObjectVersieGegevens =
        drcClientService.readEnkelvoudigInformatieobject(uuid)
            .also { assertPolicy(policyService.readDocumentRechten(it, findZaakForDocument(it)).canLezen) }
            .let(restInformatieobjectConverter::convertToRestEnkelvoudigInformatieObjectVersieGegevens)

    @PUT
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Path("informatieobject/{uuid}")
    fun updateEnkelvoudigInformatieobjectAndUploadFile(
        @PathParam("uuid") uuid: UUID,
        @QueryParam("zaak") zaakUuid: UUID,
        @Valid @MultipartForm enkelvoudigInformatieObjectVersieGegevens: RestEnkelvoudigInformatieObjectVersieGegevens
    ): RestEnkelvoudigInformatieobject {
        val enkelvoudigInformatieObject = drcClientService.readEnkelvoudigInformatieobject(uuid)
        assertPolicy(
            policyService.readDocumentRechten(
                enkelvoudigInformatieObject,
                zrcClientService.readZaak(zaakUuid)
            ).canToevoegenNieuweVersie
        )
        val enkelvoudigInformatieObjectWithLockRequest =
            restInformatieobjectConverter.convert(enkelvoudigInformatieObjectVersieGegevens)
        return notificationEchoCorrelation.sendScreenEventsDirectly(
            setOf(ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT.updated(uuid))
        ) {
            enkelvoudigInformatieObjectVersieGegevens.useOptionalUploadedContent { content ->
                enkelvoudigInformatieObjectUpdateService.updateEnkelvoudigInformatieObjectWithLockData(
                    enkelvoudigInformatieObjectUUID = uuid,
                    enkelvoudigInformatieObjectWithLockRequest = enkelvoudigInformatieObjectWithLockRequest,
                    toelichting = enkelvoudigInformatieObjectVersieGegevens.toelichting,
                    content = content
                )
            }
        }.let(restInformatieobjectConverter::convertToRestEnkelvoudigInformatieobject)
    }

    @POST
    @Path("/informatieobject/{uuid}/lock")
    fun lockDocument(@PathParam("uuid") uuid: UUID, @QueryParam("zaak") zaakUUID: UUID): Response {
        assertPolicy(
            drcClientService.readEnkelvoudigInformatieobject(uuid).let {
                !it.locked &&
                    policyService.readDocumentRechten(it, zrcClientService.readZaak(zaakUUID)).canVergrendelen
            }
        )
        enkelvoudigInformatieObjectLockService.createLock(uuid, loggedInUserInstance.get().username)
        // Hiervoor wordt door open zaak geen notificatie verstuurd. Dus zelf het ScreenEvent versturen!
        eventingService.send(ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT.updated(uuid))
        return Response.ok().build()
    }

    @POST
    @Path("/informatieobject/{uuid}/unlock")
    fun unlockDocument(@PathParam("uuid") uuid: UUID, @QueryParam("zaak") zaakUUID: UUID?): Response {
        assertPolicy(
            drcClientService.readEnkelvoudigInformatieobject(uuid).let {
                it.locked &&
                    policyService.readDocumentRechten(it, zaakUUID?.let(zrcClientService::readZaak)).canOntgrendelen
            }
        )

        enkelvoudigInformatieObjectLockService.deleteLock(uuid)
        // Hiervoor wordt door open zaak geen notificatie verstuurd. Dus zelf het ScreenEvent versturen!
        eventingService.send(ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT.updated(uuid))
        return Response.ok().build()
    }

    @GET
    @Path("informatieobject/{uuid}/historie")
    fun listInformatieobjectHistory(@PathParam("uuid") informatieobjectUUID: UUID): List<HistoryLine> {
        val enkelvoudigInformatieObject = drcClientService.readEnkelvoudigInformatieobject(informatieobjectUUID)
        assertPolicy(
            policyService.readDocumentRechten(
                enkelvoudigInformatieObject,
                findZaakForDocument(enkelvoudigInformatieObject)
            ).canLezen
        )
        return drcClientService.listAuditTrail(informatieobjectUUID)
            .let(zaakHistoryLineConverter::convert)
    }

    @GET
    @Path("informatieobject/{informatieObjectUuid}/zaakidentificaties")
    fun listZaakIdentificatiesForInformatieobject(
        @PathParam("informatieObjectUuid") informatieobjectUuid: UUID
    ): List<String> =
        drcClientService.readEnkelvoudigInformatieobject(informatieobjectUuid)
            .apply { assertPolicy(policyService.readDocumentRechten(this, findZaakForDocument(this)).canLezen) }
            .let(zrcClientService::listZaakinformatieobjecten)
            .map { zrcClientService.readZaak(it.zaak).identificatie }

    @POST
    @Path("/informatieobject/{uuid}/onderteken")
    fun ondertekenInformatieObject(
        @PathParam("uuid") uuid: UUID,
        @QueryParam("zaak") zaakUUID: UUID
    ): Response {
        val enkelvoudigInformatieobject = drcClientService.readEnkelvoudigInformatieobject(uuid)
        val zaak = zrcClientService.readZaak(zaakUUID)
        policyService.readDocumentRechten(enkelvoudigInformatieobject, zaak)
        val ondertekening = enkelvoudigInformatieobject.ondertekening
        val hasOndertekening = ondertekening?.datum != null
        assertPolicy(
            !hasOndertekening &&
                policyService.readDocumentRechten(enkelvoudigInformatieobject, zaak).canOndertekenen
        )
        enkelvoudigInformatieObjectUpdateService.ondertekenEnkelvoudigInformatieObject(uuid)

        // Hiervoor wordt door open zaak geen notificatie verstuurd. Dus zelf het ScreenEvent versturen!
        eventingService.send(ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT.updated(enkelvoudigInformatieobject))

        return Response.ok().build()
    }

    @POST
    @Path("/informatieobject/{uuid}/convert")
    @Throws(IOException::class)
    fun convertInformatieObjectToPDF(
        @PathParam("uuid") enkelvoudigInformatieobjectUUID: UUID,
        @QueryParam("zaak") zaakUUID: UUID
    ): Response {
        val document = drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieobjectUUID)
        val zaak = zrcClientService.readZaak(zaakUUID)
        assertPolicy(policyService.readDocumentRechten(document, zaak).canConverteren)
        enkelvoudigInformatieObjectConvertService.convertEnkelvoudigInformatieObjectToPDF(
            document,
            enkelvoudigInformatieobjectUUID
        )
        return Response.noContent().build()
    }

    private fun retrieveDocumentContent(uuid: UUID, version: Int?): Response {
        val enkelvoudigInformatieObject = drcClientService.readEnkelvoudigInformatieobject(uuid)
        assertPolicy(
            policyService.readDocumentRechten(
                enkelvoudigInformatieObject,
                findZaakForDocument(enkelvoudigInformatieObject)
            ).canDownloaden
        )
        val streamedDocument = readStreamedVersion(
            uuid = uuid,
            version = version,
            currentVersion = enkelvoudigInformatieObject
        )
        return Response.ok(streamDocumentContent(uuid = uuid, version = version))
            .header(
                "Content-Disposition",
                """attachment; filename="${streamedDocument.bestandsnaam}""""
            )
            .header(HttpHeaders.CONTENT_LENGTH, streamedDocument.bestandsomvang)
            .build()
    }

    private fun readStreamedVersion(uuid: UUID, version: Int?, currentVersion: EnkelvoudigInformatieObject) =
        version?.let { drcClientService.readEnkelvoudigInformatieobjectVersie(uuid, it) } ?: currentVersion

    private fun streamDocumentContent(uuid: UUID, version: Int?) =
        StreamingOutput { outputStream ->
            val documentContent = version?.let {
                drcClientService.downloadEnkelvoudigInformatieobjectVersie(uuid, it)
            } ?: drcClientService.downloadEnkelvoudigInformatieobject(uuid)
            documentContent.use { it.copyTo(outputStream) }
            outputStream.flush()
        }

    private fun isVerzendenToegestaan(informatieobject: EnkelvoudigInformatieObject): Boolean =
        informatieobject.vertrouwelijkheidaanduiding.let {
            informatieobject.status == StatusEnum.DEFINITIEF &&
                it != VertrouwelijkheidaanduidingEnum.CONFIDENTIEEL &&
                it != VertrouwelijkheidaanduidingEnum.GEHEIM &&
                it != VertrouwelijkheidaanduidingEnum.ZEER_GEHEIM &&
                informatieobject.ontvangstdatum == null &&
                informatieobject.formaat == MediaTypes.Application.PDF.mediaType
        }

    private fun listEnkelvoudigInformatieobjectenVoorZaak(
        zaak: Zaak,
        zaakAutorisatieGegevens: ZaakAutorisatieGegevens
    ): List<RestEnkelvoudigInformatieobject> =
        zaak.let(zrcClientService::listZaakinformatieobjecten)
            .map { restInformatieobjectConverter.convertToRestEnkelvoudigInformatieobject(it, zaak, zaakAutorisatieGegevens) }

    private fun listGekoppeldeZaakEnkelvoudigInformatieobjectenVoorZaak(
        zaakURI: URI,
        relatieType: RelatieType
    ): List<RestGekoppeldeZaakEnkelvoudigInformatieObject> =
        zaakURI.let(zrcClientService::readZaak)
            .let { zaak ->
                val zaakInformatieobjecten = zrcClientService.listZaakinformatieobjecten(zaak)
                if (zaakInformatieobjecten.isEmpty()) {
                    emptyList()
                } else {
                    val zaakAutorisatieGegevens = zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(
                        zrcClientService,
                        zaak
                    )
                    zaakInformatieobjecten.map {
                        restInformatieobjectConverter.convertToREST(
                            zaakInformatieObject = it,
                            relatieType = relatieType,
                            zaak = zaak,
                            zaakAutorisatieGegevens = zaakAutorisatieGegevens
                        )
                    }
                }
            }

    private fun listGekoppeldeZaakInformatieObjectenVoorZaak(
        zaak: Zaak
    ): List<RestGekoppeldeZaakEnkelvoudigInformatieObject> =
        mutableListOf<RestGekoppeldeZaakEnkelvoudigInformatieObject>().apply {
            zaak.deelzaken?.forEach {
                addAll(listGekoppeldeZaakEnkelvoudigInformatieobjectenVoorZaak(it, RelatieType.DEELZAAK))
            }
            zaak.hoofdzaak?.let {
                addAll(listGekoppeldeZaakEnkelvoudigInformatieobjectenVoorZaak(it, RelatieType.HOOFDZAAK))
            }
            zaak.gerelateerdeZaken?.forEach {
                addAll(listGekoppeldeZaakEnkelvoudigInformatieobjectenVoorZaak(it.url, RelatieType.GERELATEERD))
            }
        }

    private fun <T> RestEnkelvoudigInformatieFileUpload.useUploadedContent(block: (DocumentContent) -> T): T =
        documentContentReader.read(
            file ?: throw InputValidationFailedException(
                errorCode = ERROR_CODE_DOCUMENT_UPLOAD_INVALID,
                message = "A document cannot be uploaded without a file"
            )
        ).use(block)

    private fun <T> RestEnkelvoudigInformatieFileUpload.useOptionalUploadedContent(
        block: (DocumentContent?) -> T
    ): T = if (file == null) block(null) else useUploadedContent(block)

    private fun toRestZaakInformatieobject(zaakInformatieobject: ZaakInformatieObject): RestZaakInformatieobject {
        val zaak = zrcClientService.readZaak(zaakInformatieobject.zaak)
        val zaaktype = ztcClientService.readZaaktype(zaak.getZaaktype())
        val zaakAutorisatieGegevens = zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(zrcClientService, zaak)
        val zaakrechten = policyService.readZaakRechten(
            zaak = zaak,
            zaaktype = zaaktype,
            loggedInUser = loggedInUserInstance.get(),
            zaakAutorisatieGegevens = zaakAutorisatieGegevens
        )
        return RestZaakInformatieobject(
            zaakIdentificatie = zaak.getIdentificatie(),
            isZaakspecifiekGeautoriseerd = zaakAutorisatieGegevens.isZaakspecifiekGeautoriseerd,
            zaakRechten = zaakrechten.toRestZaakRechten(),
            zaakStartDatum = takeIf { zaakrechten.canLezen }?.let { zaak.getStartdatum() },
            zaakEinddatumGepland = takeIf { zaakrechten.canLezen }?.let { zaak.getEinddatumGepland() },
            zaaktypeOmschrijving = takeIf { zaakrechten.canLezen }?.let { zaaktype.getOmschrijving() },
            zaakStatus = takeIf { zaakrechten.canLezen }?.let {
                zaak.getStatus()?.let { statusUri ->
                    val status = zrcClientService.readStatus(statusUri)
                    val statustype = ztcClientService.readStatustype(status.getStatustype())
                    toRestZaakStatus(statustype, status)
                }
            }
        )
    }
}
