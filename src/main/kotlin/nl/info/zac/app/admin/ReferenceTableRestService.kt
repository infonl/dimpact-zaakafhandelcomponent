/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin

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
import jakarta.ws.rs.core.MediaType
import nl.info.zac.admin.ReferenceTableAdminService
import nl.info.zac.admin.ReferenceTableService
import nl.info.zac.admin.model.ReferenceTable
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.AFZENDER
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.BRP_DOELBINDING_RAADPLEEG_WAARDE
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.BRP_DOELBINDING_ZOEK_WAARDE
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.BRP_VERWERKINGSREGISTER_WAARDE
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.COMMUNICATIEKANAAL
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.SERVER_ERROR_ERROR_PAGINA_TEKST
import nl.info.zac.admin.model.ReferenceTableValue
import nl.info.zac.app.admin.model.RestReferenceTable
import nl.info.zac.app.admin.model.RestReferenceTableUpdate
import nl.info.zac.app.admin.model.toReferenceTable
import nl.info.zac.app.admin.model.toReferenceTableValue
import nl.info.zac.app.admin.model.toRestReferenceTable
import nl.info.zac.configuration.ConfigurationService.Companion.COMMUNICATIEKANAAL_EFORMULIER
import nl.info.zac.event.EventingService
import nl.info.zac.exception.ErrorCode.ERROR_CODE_REFERENCE_TABLE_SYSTEM_VALUES_CANNOT_BE_CHANGED
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.assertPolicy
import nl.info.zac.screenevent.event.FixedScreenEventResourceId
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

@Singleton
@Path("referentietabellen")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Suppress("TooManyFunctions")
@NoArgConstructor
@AllOpen
class ReferenceTableRestService @Inject constructor(
    private val referenceTableService: ReferenceTableService,
    private val referenceTableAdminService: ReferenceTableAdminService,
    private val policyService: PolicyService,
    private val eventingService: EventingService
) {
    @GET
    fun listReferenceTables(): List<RestReferenceTable> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return referenceTableService.listReferenceTables()
            .map { it.toRestReferenceTable(false) }
    }

    @POST
    fun createReferenceTable(@Valid restReferenceTable: RestReferenceTable): RestReferenceTable {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return referenceTableAdminService.createReferenceTable(
            restReferenceTable.toReferenceTable()
        ).toRestReferenceTable(
            true
        ).also { referenceTablesChanged() }
    }

    @GET
    @Path("{id}")
    fun readReferenceTableById(@PathParam("id") id: Long): RestReferenceTable {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return referenceTableService.readReferenceTable(id).toRestReferenceTable(
            true
        )
    }

    @GET
    @Path("code/{code}")
    fun readReferenceTableByCode(@PathParam("code") code: String) =
        // No authorization to allow BPMN tasks (form.io) to read reference table values and display them
        // We should consider a proper authorization with PABC
        referenceTableService.readReferenceTable(code).toRestReferenceTable(
            true
        )

    @PUT
    @Path("{id}")
    fun updateReferenceTable(
        @PathParam("id") id: Long,
        @Valid restReferenceTableUpdate: RestReferenceTableUpdate
    ): RestReferenceTable {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return referenceTableService.readReferenceTable(id).let { existingReferenceTable ->
            val systemValueNames = existingReferenceTable.values.filter { it.isSystemValue }.map { it.name }
            existingReferenceTable.updateExistingReferenceTable(
                restReferenceTableUpdate
            ).let { updatedReferenceTable ->
                if (!updatedReferenceTable.values
                        .filter { it.isSystemValue }
                        .map { it.name }
                        .containsAll(systemValueNames)
                ) { throw InputValidationFailedException(ERROR_CODE_REFERENCE_TABLE_SYSTEM_VALUES_CANNOT_BE_CHANGED) }
                referenceTableAdminService.updateReferenceTable(updatedReferenceTable)
                    .toRestReferenceTable(true)
                    .also { referenceTablesChanged() }
            }
        }
    }

    @DELETE
    @Path("{id}")
    fun deleteReferenceTable(@PathParam("id") id: Long) {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        referenceTableAdminService.deleteReferenceTable(id)
        referenceTablesChanged()
    }

    @GET
    @Path("afzender")
    fun listEmailSenders(): List<String> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return referenceTableService.readSystemReferenceTable(AFZENDER).values.let {
            getReferenceTableValueNames(it)
        }
    }

    @GET
    @Path("communicatiekanaal/{inclusiefEFormulier}")
    fun listCommunicationChannels(
        @PathParam("inclusiefEFormulier") includingEFormulier: Boolean
    ) = getReferenceTableValueNames(
        referenceTableService.readSystemReferenceTable(COMMUNICATIEKANAAL).values
    ).filter { communicationChannel -> includingEFormulier || communicationChannel != COMMUNICATIEKANAAL_EFORMULIER }

    @GET
    @Path("server-error-text")
    fun listServerErrorPageTexts(): List<String> {
        return referenceTableService.readSystemReferenceTable(SERVER_ERROR_ERROR_PAGINA_TEKST).values.let {
            getReferenceTableValueNames(it)
        }
    }

    @GET
    @Path("brp-doelbinding-zoek-waarde")
    fun listBrpDoelbindingZoekWaarden(): List<String> =
        referenceTableService.readSystemReferenceTable(BRP_DOELBINDING_ZOEK_WAARDE).values.let {
            getReferenceTableValueNames(it)
        }

    @GET
    @Path("brp-doelbinding-raadpleeg-waarde")
    fun listBrpDoelbindingRaadpleegWaarden(): List<String> =
        referenceTableService.readSystemReferenceTable(BRP_DOELBINDING_RAADPLEEG_WAARDE).values.let {
            getReferenceTableValueNames(it)
        }

    @GET
    @Path("brp-verwerkingregister-waarde")
    fun listBrpVerwerkingregisterWaarde(): List<String> =
        referenceTableService.readSystemReferenceTable(BRP_VERWERKINGSREGISTER_WAARDE).values.let {
            getReferenceTableValueNames(it)
        }

    private fun getReferenceTableValueNames(referenceTableValues: List<ReferenceTableValue>) =
        referenceTableValues.map(ReferenceTableValue::name)

    fun ReferenceTable.updateExistingReferenceTable(
        restReferenceTableUpdate: RestReferenceTableUpdate
    ) = this.apply {
        if (!isSystemReferenceTable) {
            restReferenceTableUpdate.code?.let {
                // code can only be updated for non-system reference tables
                // the data model only supports uppercase codes so convert it here to be sure
                code = it.uppercase()
            }
        }
        name = restReferenceTableUpdate.name
        values = restReferenceTableUpdate.values
            .map { it.toReferenceTableValue(this) }
            .toMutableList()
    }

    private fun referenceTablesChanged() =
        eventingService.sendAfterCommit(
            ScreenEventType.REFERENTIETABELLEN.updated(FixedScreenEventResourceId.REFERENTIETABELLEN)
        )
}
