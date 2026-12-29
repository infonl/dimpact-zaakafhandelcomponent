/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc

import jakarta.ws.rs.BeanParam
import jakarta.ws.rs.DELETE
import jakarta.ws.rs.GET
import jakarta.ws.rs.PATCH
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.MediaType
import nl.info.client.zgw.shared.exception.ZgwErrorExceptionMapper
import nl.info.client.zgw.shared.exception.ZgwValidationErrorResponseExceptionMapper
import nl.info.client.zgw.shared.model.Results
import nl.info.client.zgw.shared.model.audit.ZrcAuditTrailRegel
import nl.info.client.zgw.util.JsonbConfiguration
import nl.info.client.zgw.util.ZgwClientHeadersFactory
import nl.info.client.zgw.util.ZgwWriteRecordingFilter
import nl.info.client.zgw.zrc.exception.ZrcResponseExceptionMapper
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.RolListParameters
import nl.info.client.zgw.zrc.model.ZaakInformatieobjectListParameters
import nl.info.client.zgw.zrc.model.ZaakListParameters
import nl.info.client.zgw.zrc.model.ZaakUuid
import nl.info.client.zgw.zrc.model.ZaakWithEigenschappen
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import nl.info.client.zgw.zrc.model.generated.Resultaat
import nl.info.client.zgw.zrc.model.generated.Status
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
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParams
import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders
import org.eclipse.microprofile.rest.client.annotation.RegisterProvider
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient
import java.util.UUID

/**
 * Zaakregistratiecomponent API (also known as Zaken API) client.
 */
@RegisterRestClient(configKey = "ZGW-API-Client")
@RegisterClientHeaders(ZgwClientHeadersFactory::class)
@RegisterProvider(ZgwErrorExceptionMapper::class)
@RegisterProvider(ZgwValidationErrorResponseExceptionMapper::class)
@RegisterProvider(ZrcResponseExceptionMapper::class)
@RegisterProvider(JsonbConfiguration::class)
@RegisterProvider(ZgwWriteRecordingFilter::class)
@Path("zaken/api/v1")
@Produces(MediaType.APPLICATION_JSON)
@Suppress("TooManyFunctions")
interface ZrcClient {
    companion object {
        const val ACCEPT_CRS = "Accept-Crs"
        const val ACCEPT_CRS_VALUE = "EPSG:4326"
        const val CONTENT_CRS = "Content-Crs"
        const val CONTENT_CRS_VALUE = ACCEPT_CRS_VALUE
    }

    @GET
    @Path("zaken")
    @ClientHeaderParams(
        ClientHeaderParam(name = ACCEPT_CRS, value = arrayOf(ACCEPT_CRS_VALUE)),
        ClientHeaderParam(name = CONTENT_CRS, value = arrayOf(CONTENT_CRS_VALUE))
    )
    fun zaakList(@BeanParam parameters: ZaakListParameters): Results<Zaak>

    @GET
    @Path("zaken")
    @ClientHeaderParams(
        ClientHeaderParam(name = ACCEPT_CRS, value = arrayOf(ACCEPT_CRS_VALUE)),
        ClientHeaderParam(name = CONTENT_CRS, value = arrayOf(CONTENT_CRS_VALUE))
    )
    fun zaakListUuids(@BeanParam parameters: ZaakListParameters): Results<ZaakUuid>

    @GET
    @Path("zaken")
    @ClientHeaderParams(
        ClientHeaderParam(name = ACCEPT_CRS, value = arrayOf(ACCEPT_CRS_VALUE)),
        ClientHeaderParam(name = CONTENT_CRS, value = arrayOf(CONTENT_CRS_VALUE))
    )
    fun zaakListWithRelations(
        @BeanParam parameters: ZaakListParameters,
        @QueryParam("expand") expand: String = ZaakWithRelations.EXPAND
    ): Results<ZaakWithRelations>

    @POST
    @Path("zaken/_zoek")
    @ClientHeaderParams(
        ClientHeaderParam(name = ACCEPT_CRS, value = arrayOf(ACCEPT_CRS_VALUE)),
        ClientHeaderParam(name = CONTENT_CRS, value = arrayOf(CONTENT_CRS_VALUE))
    )
    fun zaakSearchWithEigenschappen(zaakZoekRequest: ZaakZoekRequest): Results<ZaakWithEigenschappen>

    @POST
    @Path("zaken")
    @ClientHeaderParams(
        ClientHeaderParam(name = ACCEPT_CRS, value = arrayOf(ACCEPT_CRS_VALUE)),
        ClientHeaderParam(name = CONTENT_CRS, value = arrayOf(CONTENT_CRS_VALUE))
    )
    fun zaakCreate(zaak: Zaak): Zaak

    @PATCH
    @Path("zaken/{uuid}")
    @ClientHeaderParams(
        ClientHeaderParam(name = ACCEPT_CRS, value = arrayOf(ACCEPT_CRS_VALUE)),
        ClientHeaderParam(name = CONTENT_CRS, value = arrayOf(CONTENT_CRS_VALUE))
    )
    fun zaakPartialUpdate(@PathParam("uuid") uuid: UUID, zaak: Zaak): Zaak

    @GET
    @Path("zaken/{uuid}")
    @ClientHeaderParams(
        ClientHeaderParam(name = ACCEPT_CRS, value = arrayOf(ACCEPT_CRS_VALUE)),
        ClientHeaderParam(name = CONTENT_CRS, value = arrayOf(CONTENT_CRS_VALUE))
    )
    fun zaakRead(@PathParam("uuid") uuid: UUID): Zaak

    @GET
    @Path("rollen")
    fun rolList(@BeanParam parameters: RolListParameters): Results<Rol<*>>

    @POST
    @Path("rollen")
    fun rolCreate(rol: Rol<*>): Rol<*>

    @DELETE
    @Path("rollen/{uuid}")
    fun rolDelete(@PathParam("uuid") uuid: UUID)

    @GET
    @Path("rollen/{uuid}")
    fun rolRead(@PathParam("uuid") uuid: UUID): Rol<*>

    @GET
    @Path("zaakinformatieobjecten")
    fun zaakinformatieobjectList(@BeanParam parameters: ZaakInformatieobjectListParameters): List<ZaakInformatieObject>

    @POST
    @Path("zaakinformatieobjecten")
    fun zaakinformatieobjectCreate(zaakInformatieObjectRequest: ZaakInformatieObjectRequest): ZaakInformatieObject

    @DELETE
    @Path("zaakinformatieobjecten/{uuid}")
    fun zaakinformatieobjectDelete(@PathParam("uuid") uuid: UUID)

    @POST
    @Path("statussen")
    fun statusCreate(status: Status): Status

    @GET
    @Path("statussen/{status_uuid}")
    fun statusRead(@PathParam("status_uuid") statusUUID: UUID): Status

    @POST
    @Path("resultaten")
    fun resultaatCreate(resultaat: Resultaat): Resultaat

    @GET
    @Path("resultaten/{uuid}")
    fun resultaatRead(@PathParam("uuid") resultaatUUID: UUID): Resultaat

    @PUT
    @Path("resultaten/{uuid}")
    fun resultaatUpdate(@PathParam("uuid") resultaatUUID: UUID, resultaat: Resultaat): Resultaat

    @DELETE
    @Path("resultaten/{uuid}")
    fun resultaatDelete(@PathParam("uuid") uuid: UUID)

    @GET
    @Path("zaken/{zaak_uuid}/zaakeigenschappen")
    fun zaakeigenschapList(@PathParam("zaak_uuid") zaakUUID: UUID): List<ZaakEigenschap>

    @GET
    @Path("zaken/{zaak_uuid}/zaakeigenschappen/{uuid}")
    fun zaakeigenschapRead(@PathParam("zaak_uuid") zaakUUID: UUID, @PathParam("uuid") uuid: UUID): ZaakEigenschap

    @PUT
    @Path("zaken/{zaak_uuid}/zaakeigenschappen/{uuid}")
    fun zaakEigenschapUpdate(
        @PathParam("zaak_uuid") zaakUUID: UUID,
        @PathParam("uuid") uuid: UUID,
        zaakeigenschap: ZaakEigenschap
    ): ZaakEigenschap

    @DELETE
    @Path("zaken/{zaak_uuid}/zaakeigenschappen/{uuid}")
    fun zaakeigenschapDelete(@PathParam("zaak_uuid") zaakUUID: UUID, @PathParam("uuid") uuid: UUID)

    @POST
    @Path("zaak_afsluiten/{uuid}")
    fun zaakAfsluiten(@PathParam("uuid") uuid: UUID, zaakAfsluiten: ZaakAfsluiten): ZaakAfsluiten

    @POST
    @Path("zaak_bijwerken/{uuid}")
    fun zaakBijwerken(@PathParam("uuid") uuid: UUID, zaakBijwerken: ZaakBijwerken): ZaakBijwerken

    @POST
    @Path("zaken/{zaak_uuid}/zaakeigenschappen")
    fun zaakeigenschapCreate(@PathParam("zaak_uuid") zaakUUID: UUID, zaakeigenschap: ZaakEigenschap): ZaakEigenschap

    @GET
    @Path("zaakobjecten")
    fun zaakobjectList(@BeanParam zaakobjectListParameters: ZaakobjectListParameters): Results<Zaakobject>

    @POST
    @Path("zaakobjecten")
    fun zaakobjectCreate(zaakobject: ZaakobjectRequest): Zaakobject

    @DELETE
    @Path("zaakobjecten/{uuid}")
    fun zaakobjectDelete(@PathParam("uuid") uuid: UUID)

    @GET
    @Path("zaakobjecten/{uuid}")
    fun zaakobjectRead(@PathParam("uuid") uuid: UUID): Zaakobject

    @GET
    @Path("zaken/{zaak_uuid}/audittrail")
    fun listAuditTrail(@PathParam("zaak_uuid") zaakUUID: UUID): List<ZrcAuditTrailRegel>

    @GET
    @Path("zaakinformatieobjecten/{uuid}")
    fun zaakinformatieobjectRead(@PathParam("uuid") zaakinformatieobjectUUID: UUID): ZaakInformatieObject
}
