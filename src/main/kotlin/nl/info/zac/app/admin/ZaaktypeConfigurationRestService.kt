/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin

import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.validation.Valid
import jakarta.ws.rs.BeanParam
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.admin.ReferenceTableService
import nl.info.zac.admin.ZaaktypeConfigurationBeheerService
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.ZaaktypeConfigurationService.Companion.INADMISSIBLE_TERMINATION_ID
import nl.info.zac.admin.ZaaktypeConfigurationService.Companion.INADMISSIBLE_TERMINATION_REASON
import nl.info.zac.admin.model.FormulierDefinitie
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.AFZENDER
import nl.info.zac.admin.model.ZaaktypeConfiguration
import nl.info.zac.app.admin.converter.RestProcessDefinitionConverter
import nl.info.zac.app.admin.converter.RestZaaktypeConfigurationConverter
import nl.info.zac.app.admin.model.RestProcessDefinition
import nl.info.zac.app.admin.model.RestReplyTo
import nl.info.zac.app.admin.model.RestTaakFormulierDefinitie
import nl.info.zac.app.admin.model.RestTaakFormulierVeldDefinitie
import nl.info.zac.app.admin.model.RestZaakbeeindigReden
import nl.info.zac.app.admin.model.RestZaaktypeConfiguration
import nl.info.zac.app.admin.model.RestZaaktypeConfigurationListParameters
import nl.info.zac.app.admin.model.RestZaaktypeConfigurationOverzichtResultaat
import nl.info.zac.app.admin.model.toRestReplyTos
import nl.info.zac.app.admin.model.toRestZaakbeeindigReden
import nl.info.zac.app.admin.model.toRestZaaktypeConfigurationOverzichtResultaat
import nl.info.zac.app.zaak.model.RestResultaattype
import nl.info.zac.app.zaak.model.toRestResultaatTypes
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.event.EventingService
import nl.info.zac.exception.ErrorCode.ERROR_CODE_VALIDATION_GENERIC
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.identity.IdentityService
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.assertPolicy
import nl.info.zac.screenevent.event.FixedScreenEventResourceId
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.smartdocuments.SmartDocumentsTemplatesService
import nl.info.zac.smartdocuments.rest.RestMappedSmartDocumentsTemplateGroup
import nl.info.zac.smartdocuments.rest.RestSmartDocumentsPath
import nl.info.zac.smartdocuments.rest.RestSmartDocumentsTemplateGroup
import nl.info.zac.smartdocuments.rest.isSubsetOf
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.util.UUID

@Singleton
@Path("zaakafhandelparameters")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@AllOpen
@NoArgConstructor
@Suppress("LongParameterList", "TooManyFunctions")
class ZaaktypeConfigurationRestService @Inject constructor(
    private val ztcClientService: ZtcClientService,
    private val configurationService: ConfigurationService,
    private val zaaktypeConfigurationService: ZaaktypeConfigurationService,
    private val zaaktypeConfigurationBeheerService: ZaaktypeConfigurationBeheerService,
    private val referenceTableService: ReferenceTableService,
    private val restZaaktypeConfigurationConverter: RestZaaktypeConfigurationConverter,
    private val processDefinitionConverter: RestProcessDefinitionConverter,
    private val smartDocumentsTemplatesService: SmartDocumentsTemplatesService,
    private val policyService: PolicyService,
    private val identityService: IdentityService,
    private val eventingService: EventingService
) {
    /**
     * Lists the process definitions of all process engines that a zaaktype can be bound to, each with the plan items
     * that a beheerder can configure for it.
     */
    @GET
    @Path("process-definitions")
    fun listBindableProcessDefinitions(): List<RestProcessDefinition> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return processDefinitionConverter.listProcessDefinitions()
    }

    /**
     * Lists one page of the zaaktype configurations of the default catalogus that match the filters, in the
     * requested order, with the zaaktypes and process definitions of all configurations to filter on.
     */
    @GET
    fun listZaaktypeConfigurationPage(
        @BeanParam @Valid restZaaktypeConfigurationListParameters: RestZaaktypeConfigurationListParameters
    ): RestZaaktypeConfigurationOverzichtResultaat {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return listRestZaaktypeConfigurationOverzichten()
            .toRestZaaktypeConfigurationOverzichtResultaat(restZaaktypeConfigurationListParameters)
    }

    @GET
    @Path("{zaaktypeUUID}")
    fun readZaaktypeConfiguration(@PathParam("zaaktypeUUID") zaakTypeUUID: UUID): RestZaaktypeConfiguration {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return findOrCreateConfiguration(zaakTypeUUID).toRestZaaktypeConfigurationForBeheer()
    }

    /**
     * Creates or updates the configuration of a zaaktype version and binds it to its process definition.
     *
     * @param zaaktypeUUID the zaaktype version that the configuration belongs to
     * @param restZaaktypeConfiguration the configuration to store; when the zaaktype version already has a
     * configuration, that configuration is updated
     * @throws InputValidationFailedException if the configuration belongs to another zaaktype version than
     * [zaaktypeUUID], if it names no process definition, if the productaanvraagtype is already in use by another active
     * zaaktype, if it binds a configuration to another engine or process definition while its zaaktype version has
     * zaken, or if it binds a configuration to another BPMN process definition that has no active version
     */
    @PUT
    @Path("{zaaktypeUUID}")
    fun createOrUpdateZaaktypeConfiguration(
        @PathParam("zaaktypeUUID") zaaktypeUUID: UUID,
        @Valid restZaaktypeConfiguration: RestZaaktypeConfiguration
    ): RestZaaktypeConfiguration {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        if (restZaaktypeConfiguration.zaaktype.uuid != zaaktypeUUID) {
            throw InputValidationFailedException(
                errorCode = ERROR_CODE_VALIDATION_GENERIC,
                message = "The configuration belongs to zaaktype '${restZaaktypeConfiguration.zaaktype.uuid}' " +
                    "and not to zaaktype '$zaaktypeUUID'"
            )
        }
        val processDefinition = restZaaktypeConfiguration.processDefinition
            ?: throw InputValidationFailedException(
                errorCode = ERROR_CODE_VALIDATION_GENERIC,
                message = "The configuration of zaaktype '$zaaktypeUUID' names no process definition"
            )
        restZaaktypeConfiguration.productaanvraagtype?.also { productaanvraagtype ->
            zaaktypeConfigurationBeheerService.checkProductaanvraagtypeIsNotInUse(
                productaanvraagtype = productaanvraagtype,
                zaaktypeOmschrijving = restZaaktypeConfiguration.zaaktype.omschrijving.orEmpty()
            )
        }
        restZaaktypeConfiguration.defaultBehandelaarId?.let { defaultBehandelaarId ->
            restZaaktypeConfiguration.defaultGroepId?.let { defaultGroepId ->
                identityService.validateIfUserIsInGroup(defaultBehandelaarId, defaultGroepId)
            }
        }
        val isProcessDefinitionStillChangeable =
            zaaktypeConfigurationBeheerService.checkProcessBindingAndReadChangeability(
                zaaktypeUuid = zaaktypeUUID,
                processEngine = processDefinition.processEngine,
                definitionKey = processDefinition.key
            )
        return restZaaktypeConfigurationConverter.toZaaktypeConfiguration(restZaaktypeConfiguration)
            .let(zaaktypeConfigurationBeheerService::storeConfiguration)
            .let { restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(it, inclusiefRelaties = true) }
            .apply { isProcessDefinitionChangeable = isProcessDefinitionStillChangeable }
            .also { zaaktypeConfigurationChanged(zaaktypeUUID) }
    }

    /**
     * Retrieve all possible zaakbeeindig-redenen
     *
     * @return list of zaakbeeindig-redenen
     */
    @GET
    @Path("zaakbeeindigredenen")
    fun listZaakbeeindigRedenen(): List<RestZaakbeeindigReden> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return zaaktypeConfigurationService.listZaakbeeindigRedenen().map { it.toRestZaakbeeindigReden() }
    }

    /**
     * Retrieve zaakbeeindig redenen for a zaaktype
     *
     * @return list of zaakbeeindig-redenen
     */
    @GET
    @Path("zaakbeeindigredenen/{zaaktypeUUID}")
    fun listZaakbeeindigRedenenForZaaktype(
        @PathParam("zaaktypeUUID") zaaktypeUUID: UUID
    ): List<RestZaakbeeindigReden> =
        createHardcodedZaakTerminationReasons() + readManagedZaakTerminationReasons(zaaktypeUUID)

    /**
     * Retrieve all resultaattypes for a zaaktype.
     * This function is identical except for the policy check to [nl.info.zac.app.zaak.ZaakRestService.listResultaattypesForZaaktype]
     * and should be merged with that function.
     *
     * @param zaaktypeUUID the id of the zaaktype
     * @return list of resultaattypes
     */
    @GET
    @Path("resultaattypes/{zaaktypeUUID}")
    fun listResultaattypesForZaaktypeForAdmins(@PathParam("zaaktypeUUID") zaaktypeUUID: UUID): List<RestResultaattype> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return ztcClientService.readResultaattypen(
            ztcClientService.readZaaktype(zaaktypeUUID).url
        ).toRestResultaatTypes()
    }

    /**
     * Retrieve all formulier definities that can be linked to a HUMAN_TASK_PLAN_ITEM
     *
     * @return lijst of formulier definities
     */
    @GET
    @Path("formulierdefinities")
    fun listTaskFormDefinitions(): List<RestTaakFormulierDefinitie> =
        FormulierDefinitie.entries.toTypedArray()
            .map {
                RestTaakFormulierDefinitie(
                    it.name,
                    it.veldDefinities.map { formulierVeldDefinitie ->
                        RestTaakFormulierVeldDefinitie(
                            formulierVeldDefinitie.name,
                            formulierVeldDefinitie.defaultTabel.name
                        )
                    }
                )
            }

    /**
     * Retrieve all possible reply-tos
     *
     * @return sorted list of reply-tos
     */
    @GET
    @Path("replyTo")
    fun listReplyTos(): List<RestReplyTo> =
        referenceTableService.readSystemReferenceTable(AFZENDER).let { referenceTable ->
            referenceTableService.listReferenceTableValuesSorted(referenceTable).toRestReplyTos()
        }

    @GET
    @Path("smartdocuments-templates")
    fun listSmartDocumentsTemplates(): Set<RestSmartDocumentsTemplateGroup> {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        return smartDocumentsTemplatesService.listTemplates()
    }

    @PUT
    @Path("smartdocuments-group-template-names")
    fun listSmartDocumentsGroupTemplateNames(
        group: RestSmartDocumentsPath
    ) =
        // No authorization to allow BPMN tasks (form.io) to read template names and display them
        // We should consider a proper authorization with PABC
        smartDocumentsTemplatesService.listGroupTemplateNames(group.path)

    @PUT
    @Path("smartdocuments-template-group")
    fun getSmartDocumentsGroup(
        group: RestSmartDocumentsPath
    ): RestSmartDocumentsTemplateGroup =
        // No authorization to allow BPMN tasks (form.io) to read template group names and display them
        // We should consider a proper authorization with PABC
        smartDocumentsTemplatesService.getTemplateGroup(group.path)

    @GET
    @Path("{zaakafhandelUUID}/smartdocuments-templates-mapping")
    fun getSmartDocumentsTemplatesMapping(
        @PathParam("zaakafhandelUUID") zaaktypeUuid: UUID
    ): Set<RestMappedSmartDocumentsTemplateGroup> =
        smartDocumentsTemplatesService.getTemplatesMapping(zaaktypeUuid)

    @POST
    @Path("{zaakafhandelUUID}/smartdocuments-templates-mapping")
    fun storeSmartDocumentsTemplatesMapping(
        @PathParam("zaakafhandelUUID") zaaktypeUuid: UUID,
        restTemplateGroups: Set<RestMappedSmartDocumentsTemplateGroup>
    ) {
        assertPolicy(policyService.readOverigeRechten().canBeheren)
        val smartDocumentsTemplates = smartDocumentsTemplatesService.listTemplates()
        restTemplateGroups isSubsetOf smartDocumentsTemplates
        smartDocumentsTemplatesService.storeTemplatesMapping(restTemplateGroups, zaaktypeUuid)
        zaaktypeConfigurationChanged(zaaktypeUuid)
    }

    private fun createHardcodedZaakTerminationReasons() =
        listOf(
            RestZaakbeeindigReden(
                id = INADMISSIBLE_TERMINATION_ID,
                naam = INADMISSIBLE_TERMINATION_REASON
            )
        )

    private fun readManagedZaakTerminationReasons(zaaktypeUUID: UUID): List<RestZaakbeeindigReden> =
        zaaktypeConfigurationService.findConfiguration(zaaktypeUUID)
            ?.getZaakbeeindigParameters()
            ?.map { it.zaakbeeindigReden.toRestZaakbeeindigReden() }
            .orEmpty()

    private fun listRestZaaktypeConfigurationOverzichten() =
        ztcClientService.listZaaktypen(configurationService.readDefaultCatalogusURI())
            .map { zaaktype ->
                restZaaktypeConfigurationConverter.toRestZaaktypeConfigurationOverzicht(
                    zaaktypeConfiguration = findOrCreateConfiguration(zaaktype.url.extractUuid()),
                    zaaktype = zaaktype
                )
            }

    /**
     * Only the beheer screen of one zaaktype version needs [RestZaaktypeConfiguration.isProcessDefinitionChangeable],
     * so only it pays for the Open Zaak call that this needs.
     */
    private fun ZaaktypeConfiguration.toRestZaaktypeConfigurationForBeheer() =
        restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(this, inclusiefRelaties = true).apply {
            isProcessDefinitionChangeable = zaaktypeConfigurationBeheerService.isProcessDefinitionChangeable(
                this@toRestZaaktypeConfigurationForBeheer
            )
        }

    /**
     * Returns the configuration of the zaaktype version, or a new one when the zaaktype version has none yet, so that
     * a beheerder can configure it.
     */
    private fun findOrCreateConfiguration(zaaktypeUuid: UUID) =
        zaaktypeConfigurationService.findConfiguration(zaaktypeUuid)
            ?: ZaaktypeConfiguration().apply { this.zaaktypeUuid = zaaktypeUuid }

    private fun zaaktypeConfigurationChanged(zaaktypeUuid: UUID) =
        eventingService.sendAfterCommit(
            ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated(
                FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES,
                zaaktypeUuid.toString()
            )
        )
}
