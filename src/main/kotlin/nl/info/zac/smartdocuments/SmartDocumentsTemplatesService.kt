/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.smartdocuments

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.persistence.EntityManager
import jakarta.transaction.Transactional
import jakarta.transaction.Transactional.TxType.REQUIRED
import jakarta.transaction.Transactional.TxType.SUPPORTS
import nl.info.client.smartdocuments.model.document.Selection
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.exception.ZaaktypeConfigurationNotFoundException
import nl.info.zac.admin.model.ZaaktypeConfiguration
import nl.info.zac.log.Outcome
import nl.info.zac.log.ZaaktypeEvent
import nl.info.zac.log.ZacLogger
import nl.info.zac.smartdocuments.exception.SmartDocumentsConfigurationException
import nl.info.zac.smartdocuments.log.InformatieobjecttypeMappingLookupStarted
import nl.info.zac.smartdocuments.log.PersistedTemplateMappingReadStarted
import nl.info.zac.smartdocuments.log.TemplateMappingDeletionCompleted
import nl.info.zac.smartdocuments.log.TemplateMappingSource
import nl.info.zac.smartdocuments.rest.RestMappedSmartDocumentsTemplateGroup
import nl.info.zac.smartdocuments.rest.RestSmartDocumentsTemplateGroup
import nl.info.zac.smartdocuments.rest.findGroupById
import nl.info.zac.smartdocuments.rest.group
import nl.info.zac.smartdocuments.rest.resolveCurrentNames
import nl.info.zac.smartdocuments.rest.toRestSmartDocumentsTemplateGroup
import nl.info.zac.smartdocuments.rest.toRestSmartDocumentsTemplateGroupSet
import nl.info.zac.smartdocuments.rest.toSmartDocumentsTemplateGroupSet
import nl.info.zac.smartdocuments.templates.model.SmartDocumentsTemplate
import nl.info.zac.smartdocuments.templates.model.SmartDocumentsTemplateGroup
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.logging.Level

@ApplicationScoped
@Transactional(SUPPORTS)
@NoArgConstructor
@AllOpen
@Suppress("TooManyFunctions")
class SmartDocumentsTemplatesService @Inject constructor(
    private val entityManager: EntityManager,
    private val smartDocumentsService: SmartDocumentsService,
    private val zaaktypeConfigurationService: ZaaktypeConfigurationService,
) {
    companion object {
        private val LOG = ZacLogger.getLogger(SmartDocumentsTemplatesService::class)
    }

    /**
     * Lists all SmartDocuments template available
     */
    fun listTemplates() =
        if (smartDocumentsService.isEnabled()) {
            smartDocumentsService.listTemplates().toRestSmartDocumentsTemplateGroupSet()
        } else {
            emptySet()
        }

    /**
     * Lists all SmartDocuments template names for a template group.
     *
     * @param groupPath path to the template group, starting with the root group.
     * @return A list of template names in the group
     */
    fun listGroupTemplateNames(groupPath: List<String>) =
        if (smartDocumentsService.isEnabled()) {
            listTemplates().group(groupPath).templates?.map { it.name }.orEmpty()
        } else {
            emptyList()
        }

    /**
     * Return SmartDocuments template group data
     *
     * @param groupPath path to the template group, starting with the root group.
     * @return A list of template names in the group
     */
    fun getTemplateGroup(groupPath: List<String>): RestSmartDocumentsTemplateGroup =
        if (smartDocumentsService.isEnabled()) {
            listTemplates().group(groupPath)
        } else {
            throw SmartDocumentsConfigurationException("Smart documents is disabled")
        }

    /**
     * Stores template mapping for zaaktypeConfiguration
     *
     * @param restTemplateGroups a set of RESTSmartDocumentsTemplateGroup objects to store
     * @param zaaktypeUUID UUID of the zaaktype
     */
    @Transactional(REQUIRED)
    fun storeTemplatesMapping(
        restTemplateGroups: Set<RestMappedSmartDocumentsTemplateGroup>,
        zaaktypeUUID: UUID
    ) {
        LOG.fine (ZaaktypeEvent.TemplateMappingStorageStarted(zaaktypeUuid = zaaktypeUUID))

        (
            zaaktypeConfigurationService.findConfiguration(zaaktypeUUID)
                ?: throw ZaaktypeConfigurationNotFoundException("No zaaktype configuration found for zaaktype UUID $zaaktypeUUID")
            ).let {
            restTemplateGroups.toSmartDocumentsTemplateGroupSet(it).let { modelTemplateGroups ->
                deleteTemplateMapping(zaaktypeUUID)
                modelTemplateGroups.forEach { templateGroup ->
                    entityManager.merge(templateGroup)
                }
            }
        }
    }

    private fun getZaaktypeConfigurationId(zaaktypeUUID: UUID): Long? =
        zaaktypeConfigurationService.findConfiguration(zaaktypeUUID)?.id

    /**
     * Deletes all template groups and templates for a zaaktypeConfiguration
     *
     * @param zaaktypeUUID UUID of the zaaktype
     * @return the number of entities deleted
     */
    @Transactional(REQUIRED)
    @Suppress("TooGenericExceptionCaught")
    fun deleteTemplateMapping(
        zaaktypeUUID: UUID
    ): Int {
        val startTime = System.nanoTime()
        var deletedCount: Int? = null
        var errorType: String? = null
        try {
            return deleteTemplateGroups(zaaktypeUUID).also { deletedCount = it }
        } catch (runtimeException: RuntimeException) {
            errorType = runtimeException.javaClass.name
            throw runtimeException
        } finally {
            LOG.log(
                if (deletedCount != null) Level.INFO else Level.WARNING,
                TemplateMappingDeletionCompleted(
                    zaaktypeUuid = zaaktypeUUID,
                    deletedCount = deletedCount,
                    outcome = if (deletedCount != null) Outcome.SUCCESS else Outcome.FAILURE,
                    durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime),
                    errorType = errorType
                )
            )
        }
    }

    private fun deleteTemplateGroups(zaaktypeUUID: UUID): Int {
        entityManager.criteriaBuilder.let { builder ->
            builder.createCriteriaDelete(SmartDocumentsTemplateGroup::class.java).let { query ->
                query.from(SmartDocumentsTemplateGroup::class.java).let { root ->
                    query.where(
                        builder.equal(
                            root.get<ZaaktypeConfiguration>(SmartDocumentsTemplateGroup::zaaktypeConfiguration.name)
                                .get<Long>("id"),
                            getZaaktypeConfigurationId(zaaktypeUUID)
                        )
                    )
                    return entityManager.createQuery(query).executeUpdate()
                }
            }
        }
    }

    /**
     * Copies SmartDocuments template mappings from a previous zaaktype to a new zaaktype.
     *
     * @param previousZaaktypeUuid UUID of the zaaktype to copy mappings from
     * @param newZaaktypeUuid UUID of the zaaktype to copy mappings to
     */
    @Transactional(REQUIRED)
    fun copySmartDocumentsTemplateMappings(previousZaaktypeUuid: UUID, newZaaktypeUuid: UUID) {
        val templateMappings = fetchPersistedMapping(previousZaaktypeUuid)
        storeTemplatesMapping(templateMappings, newZaaktypeUuid)
    }

    /**
     * Lists all template groups for a zaaktypeConfiguration, with names resolved live from SmartDocuments.
     *
     * @param zaaktypeUuid UUID of a zaaktype
     * @return a set of all RESTSmartDocumentsTemplateGroup for the zaaktypeConfiguration
     */
    fun getTemplatesMapping(
        zaaktypeUuid: UUID
    ): Set<RestMappedSmartDocumentsTemplateGroup> =
        fetchPersistedMapping(zaaktypeUuid).let { persistedMapping ->
            if (persistedMapping.isEmpty()) persistedMapping else persistedMapping.resolveCurrentNames(listTemplates())
        }

    /**
     * Reads the persisted template mapping for a zaaktypeConfiguration straight from ZAC's own database,
     * without any live SmartDocuments read.
     */
    private fun fetchPersistedMapping(zaaktypeUuid: UUID): Set<RestMappedSmartDocumentsTemplateGroup> =
        if (!smartDocumentsService.isEnabled()) {
            LOG.fine (PersistedTemplateMappingReadStarted(zaaktypeUuid, TemplateMappingSource.SMART_DOCUMENTS_DISABLED))
            emptySet()
        } else if (zaaktypeConfigurationService.findConfiguration(zaaktypeUuid) == null) {
            // A zaaktype configuration is only persisted after first save — return empty set rather than querying with a null id
            LOG.fine (PersistedTemplateMappingReadStarted(zaaktypeUuid, TemplateMappingSource.NO_ZAAKTYPE_CONFIGURATION))
            emptySet()
        } else {
            LOG.fine (PersistedTemplateMappingReadStarted(zaaktypeUuid, TemplateMappingSource.PERSISTED_MAPPING))
            fetchTemplatesMapping(zaaktypeUuid)
        }

    private fun fetchTemplatesMapping(zaaktypeUUID: UUID): Set<RestMappedSmartDocumentsTemplateGroup> =
        entityManager.criteriaBuilder.let { builder ->
            builder.createQuery(SmartDocumentsTemplateGroup::class.java).let { query ->
                query.from(SmartDocumentsTemplateGroup::class.java).let { root ->
                    entityManager.createQuery(
                        query.select(root)
                            .where(
                                builder.and(
                                    builder.equal(
                                        root.get<ZaaktypeConfiguration>(
                                            SmartDocumentsTemplateGroup::zaaktypeConfiguration.name
                                        )
                                            .get<Long>("id"),
                                        getZaaktypeConfigurationId(zaaktypeUUID)
                                    ),
                                    builder.isNull(root.get<SmartDocumentsTemplateGroup>("parent"))
                                )
                            )
                    ).resultList.toSet()
                }
            }
        }.toRestSmartDocumentsTemplateGroup()

    /**
     * Get the information object type UUID for a pair of group-template in a zaaktypeConfiguration
     *
     * @param zaaktypeUUID UUID of a zaaktype
     * @param templateGroupId name of a template group
     * @param templateId name of a template under the group
     * @return information object type UUID associated with this pair
     */
    @Suppress("NestedBlockDepth")
    fun getInformationObjectTypeUUID(
        zaaktypeUUID: UUID,
        templateGroupId: String,
        templateId: String
    ): UUID {
        LOG.fine (
            InformatieobjecttypeMappingLookupStarted(
                zaaktypeUuid = zaaktypeUUID,
                templateGroupId = templateGroupId,
                templateId = templateId
            )
        )

        return entityManager.criteriaBuilder.let { builder ->
            builder.createQuery(UUID::class.java).let { criteriaQuery ->
                criteriaQuery.from(SmartDocumentsTemplate::class.java).let { root ->
                    criteriaQuery.select(
                        root.get(SmartDocumentsTemplate::informatieObjectTypeUUID.name)
                    ).where(
                        builder.and(
                            builder.equal(
                                root.get<ZaaktypeConfiguration>(
                                    SmartDocumentsTemplate::zaaktypeConfiguration.name
                                )
                                    .get<Long>("id"),
                                getZaaktypeConfigurationId(zaaktypeUUID)
                            ),
                            builder.equal(
                                root.get<SmartDocumentsTemplateGroup>(
                                    SmartDocumentsTemplate::templateGroup.name
                                )
                                    .get<String>(SmartDocumentsTemplateGroup::smartDocumentsId.name),
                                templateGroupId
                            ),
                            builder.equal(
                                root.get<String>(
                                    SmartDocumentsTemplate::smartDocumentsId.name
                                ),
                                templateId
                            )
                        )
                    ).let { selectQuery ->
                        entityManager.createQuery(selectQuery)
                            .setMaxResults(1)
                            .resultList.firstOrNull()
                    } ?: throw SmartDocumentsConfigurationException(
                        "No information object type mapped for template group id " +
                            "$templateGroupId and template id $templateId"
                    )
                }
            }
        }
    }

    /**
     * Resolves the current template group name and template name directly from SmartDocuments, matched by id,
     * instead of the name persisted in ZAC's own database, and returns them as a ready-to-send [Selection].
     * Both names are resolved from a single live SmartDocuments read, since a persisted name can go stale
     * the moment either is renamed in SmartDocuments.
     *
     * The template is looked up as a DIRECT child of the resolved template group, not anywhere in the live
     * tree: if SmartDocuments moved the template to a different group, the two ids no longer describe one
     * real selection, so this fails instead of silently sending a mismatched template-group/template pair
     * to SmartDocuments.
     *
     * @param templateGroupId SmartDocuments' id of a template group
     * @param templateId SmartDocuments' id of a template
     * @return a [Selection] holding the current template group name and template name
     * @throws SmartDocumentsConfigurationException when the group no longer exists, or the template is not
     * (or no longer) a direct child of that group, in SmartDocuments
     */
    fun readCurrentSelection(templateGroupId: String, templateId: String) =
        listTemplates().let { currentTemplateGroups ->
            val currentGroup = currentTemplateGroups.findGroupById(templateGroupId)
                ?: throw SmartDocumentsConfigurationException(
                    "Template group with id $templateGroupId no longer exists in SmartDocuments"
                )
            Selection(
                templateGroup = currentGroup.name,
                template = currentGroup.templates?.find { it.id == templateId }?.name
                    ?: throw SmartDocumentsConfigurationException(
                        "Template with id $templateId is not (or no longer) a template of template group " +
                            "with id $templateGroupId in SmartDocuments"
                    )
            )
        }
}
