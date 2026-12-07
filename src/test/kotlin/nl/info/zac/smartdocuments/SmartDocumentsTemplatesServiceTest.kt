/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.smartdocuments

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceException
import jakarta.persistence.Query
import jakarta.persistence.TypedQuery
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.CriteriaDelete
import jakarta.persistence.criteria.CriteriaQuery
import jakarta.persistence.criteria.Path
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import nl.info.client.smartdocuments.model.createsmartDocumentsTemplatesResponse
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.exception.RequestedZaaktypeConfigurationNotFoundException
import nl.info.zac.admin.model.ZaaktypeConfiguration
import nl.info.zac.smartdocuments.exception.SmartDocumentsConfigurationException
import nl.info.zac.smartdocuments.templates.model.SmartDocumentsTemplate
import nl.info.zac.smartdocuments.templates.model.SmartDocumentsTemplateGroup
import nl.info.zac.smartdocuments.templates.model.createSmartDocumentsTemplateGroup
import java.util.UUID

class SmartDocumentsTemplatesServiceTest : BehaviorSpec({
    val entityManager = mockk<EntityManager>()
    val smartDocumentsService = mockk<SmartDocumentsService>()
    val zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
    val smartDocumentsTemplatesService = SmartDocumentsTemplatesService(
        entityManager = entityManager,
        smartDocumentsService = smartDocumentsService,
        zaaktypeConfigurationService = zaaktypeConfigurationService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    given("SmartDocuments is enabled and contains a list of templates") {
        val smartDocumentsTemplatesResponse = createsmartDocumentsTemplatesResponse()
        every { smartDocumentsService.listTemplates() } returns smartDocumentsTemplatesResponse
        every { smartDocumentsService.isEnabled() } returns true

        `when`("a list of template is requested") {
            val restSmartDocumentsTemplateGroupSet = smartDocumentsTemplatesService.listTemplates()

            then("the template is returned") {
                restSmartDocumentsTemplateGroupSet.size shouldBe
                    smartDocumentsTemplatesResponse.documentsStructure.templatesStructure.templateGroups.size
            }
        }

        `when`("list template names for a first-level group is called") {
            val templateNames = smartDocumentsTemplatesService.listGroupTemplateNames(listOf("Dimpact"))

            then("it should return a list of template names") {
                templateNames shouldBe listOf("Aanvullende informatie nieuw", "Aanvullende informatie oud")
            }
        }

        `when`("list template names for a nested level group is called") {
            val templateNames = smartDocumentsTemplatesService.listGroupTemplateNames(
                listOf(
                    "Dimpact",
                    "fakeTemplateGroup1"
                )
            )

            then("it should return a list of template names") {
                templateNames shouldBe listOf("Data Test", "OpenZaakTest")
            }
        }

        `when`("list template names for a non-existent first-level group is called") {
            val exception = shouldThrow<IllegalArgumentException> {
                smartDocumentsTemplatesService.listGroupTemplateNames(listOf("no such group"))
            }

            then("it should return a list of template names") {
                exception.message shouldContain "no such group"
            }
        }

        `when`("list template names for a non-existent nested group is called") {
            val exception = shouldThrow<IllegalArgumentException> {
                smartDocumentsTemplatesService.listGroupTemplateNames(
                    listOf("Dimpact", "no such group")
                )
            }

            then("it should return a list of template names") {
                exception.message shouldContain "Dimpact, no such group"
            }
        }

        `when`("the current selection is requested for an existing template group and template") {
            val nestedGroup = smartDocumentsTemplatesResponse.documentsStructure.templatesStructure
                .templateGroups.first().templateGroups!!.first()
            val nestedTemplate = nestedGroup.templates!!.first()

            val currentSelection = smartDocumentsTemplatesService.readCurrentSelection(
                templateGroupId = nestedGroup.id,
                templateId = nestedTemplate.id
            )

            then("the current template group name and template name are returned") {
                currentSelection.templateGroup shouldBe nestedGroup.name
                currentSelection.template shouldBe nestedTemplate.name
            }
        }

        `when`("the current selection is requested for a template group id that no longer exists") {
            val exception = shouldThrow<SmartDocumentsConfigurationException> {
                smartDocumentsTemplatesService.readCurrentSelection(
                    templateGroupId = "no such group id",
                    templateId = "irrelevant template id"
                )
            }

            then("exception is thrown") {
                exception.message shouldContain "no such group id"
            }
        }

        `when`("the current selection is requested for a template id that no longer exists") {
            val rootGroup = smartDocumentsTemplatesResponse.documentsStructure.templatesStructure
                .templateGroups.first()

            val exception = shouldThrow<SmartDocumentsConfigurationException> {
                smartDocumentsTemplatesService.readCurrentSelection(
                    templateGroupId = rootGroup.id,
                    templateId = "no such template id"
                )
            }

            then("exception is thrown") {
                exception.message shouldContain "no such template id"
            }
        }

        `when`("the current selection is requested for a template that exists, but not under the given template group") {
            val nestedGroups = smartDocumentsTemplatesResponse.documentsStructure.templatesStructure
                .templateGroups.first().templateGroups!!
            val templateGroup = nestedGroups.first()
            val templateFromADifferentGroup = nestedGroups.last().templates!!.first()

            val exception = shouldThrow<SmartDocumentsConfigurationException> {
                smartDocumentsTemplatesService.readCurrentSelection(
                    templateGroupId = templateGroup.id,
                    templateId = templateFromADifferentGroup.id
                )
            }

            then("exception is thrown instead of returning a mismatched template group and template pair") {
                exception.message shouldContain templateFromADifferentGroup.id
                exception.message shouldContain templateGroup.id
            }
        }
    }

    given("A missing mapping") {
        val zaaktypeUUID = UUID.randomUUID()
        val zaakafhandelParametersId = 1L
        val templateGroupId = "template group id"
        val templateId = "template id"

        val criteriaBuilder = mockk<CriteriaBuilder>()
        val criteriaQuery = mockk<CriteriaQuery<UUID>>()
        val root = mockk<Root<SmartDocumentsTemplate>>()
        val namePath = mockk<Path<UUID>>()
        val zaaktypeConfigurationPath = mockk<Path<ZaaktypeConfiguration>>()
        val longPath = mockk<Path<Long>>()
        val stringPath = mockk<Path<String>>()
        val templateGroupPath = mockk<Path<SmartDocumentsTemplateGroup>>()
        val templatePath = mockk<Path<SmartDocumentsTemplate>>()
        val predicate = mockk<Predicate>()
        val zaaktypeConfiguration = mockk<ZaaktypeConfiguration>()
        val typedQuery = mockk<TypedQuery<UUID>>()

        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery

        every { criteriaBuilder.createQuery(UUID::class.java) } returns criteriaQuery
        every { criteriaBuilder.and(any<Predicate>(), any<Predicate>(), any<Predicate>()) } returns predicate
        every { criteriaBuilder.equal(longPath, zaakafhandelParametersId) } returns predicate
        every { criteriaBuilder.equal(stringPath, templateGroupId) } returns predicate
        every { criteriaBuilder.equal(templatePath, templateId) } returns predicate

        every { criteriaQuery.select(namePath) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.from(SmartDocumentsTemplate::class.java) } returns root

        every { root.get<UUID>("informatieObjectTypeUUID") } returns namePath
        every { root.get<ZaaktypeConfiguration>("zaaktypeConfiguration") } returns zaaktypeConfigurationPath
        every { root.get<SmartDocumentsTemplateGroup>("templateGroup") } returns templateGroupPath
        every { root.get<SmartDocumentsTemplate>("smartDocumentsId") } returns templatePath

        every { zaaktypeConfigurationPath.get<Long>("id") } returns longPath
        every { templateGroupPath.get<String>("smartDocumentsId") } returns stringPath

        every {
            zaaktypeConfigurationService.findConfiguration(zaaktypeUUID)
        } returns zaaktypeConfiguration
        every { zaaktypeConfiguration.id } returns zaakafhandelParametersId

        every { typedQuery.setMaxResults(any<Int>()) } returns typedQuery
        every { typedQuery.resultList } returns emptyList()

        `when`("information object UUID is requested") {
            val exception = shouldThrow<SmartDocumentsConfigurationException> {
                smartDocumentsTemplatesService.getInformationObjectTypeUUID(
                    zaaktypeUUID,
                    templateGroupId,
                    templateId
                )
            }

            then("exception is thrown") {
                exception.message shouldContain templateGroupId
                exception.message shouldContain templateId
            }
        }
    }

    given("An existing mapping") {
        val zaaktypeUUID = UUID.randomUUID()
        val zaakafhandelParametersId = 1L
        val templateGroupId = "template group id"
        val templateId = "template id"
        val informationObjectTypeUUID = UUID.randomUUID()

        val criteriaBuilder = mockk<CriteriaBuilder>()
        val criteriaQuery = mockk<CriteriaQuery<UUID>>()
        val root = mockk<Root<SmartDocumentsTemplate>>()
        val namePath = mockk<Path<UUID>>()
        val zaaktypeConfigurationPath = mockk<Path<ZaaktypeConfiguration>>()
        val longPath = mockk<Path<Long>>()
        val stringPath = mockk<Path<String>>()
        val templateGroupPath = mockk<Path<SmartDocumentsTemplateGroup>>()
        val templatePath = mockk<Path<SmartDocumentsTemplate>>()
        val predicate = mockk<Predicate>()
        val zaaktypeConfiguration = mockk<ZaaktypeConfiguration>()
        val typedQuery = mockk<TypedQuery<UUID>>()

        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery

        every { criteriaBuilder.createQuery(UUID::class.java) } returns criteriaQuery
        every { criteriaBuilder.and(any<Predicate>(), any<Predicate>(), any<Predicate>()) } returns predicate
        every { criteriaBuilder.equal(longPath, zaakafhandelParametersId) } returns predicate
        every { criteriaBuilder.equal(stringPath, templateGroupId) } returns predicate
        every { criteriaBuilder.equal(templatePath, templateId) } returns predicate

        every { criteriaQuery.select(namePath) } returns criteriaQuery
        every { criteriaQuery.where(any<Predicate>()) } returns criteriaQuery
        every { criteriaQuery.from(SmartDocumentsTemplate::class.java) } returns root

        every { root.get<UUID>("informatieObjectTypeUUID") } returns namePath
        every { root.get<ZaaktypeConfiguration>("zaaktypeConfiguration") } returns zaaktypeConfigurationPath
        every { root.get<SmartDocumentsTemplateGroup>("templateGroup") } returns templateGroupPath
        every { root.get<SmartDocumentsTemplate>("smartDocumentsId") } returns templatePath

        every { zaaktypeConfigurationPath.get<Long>("id") } returns longPath
        every { templateGroupPath.get<String>("smartDocumentsId") } returns stringPath

        every {
            zaaktypeConfigurationService.findConfiguration(zaaktypeUUID)
        } returns zaaktypeConfiguration
        every { zaaktypeConfiguration.id } returns zaakafhandelParametersId

        every { typedQuery.setMaxResults(any<Int>()) } returns typedQuery
        every { typedQuery.resultList } returns listOf(informationObjectTypeUUID)

        `when`("information object UUID is requested") {
            val result = smartDocumentsTemplatesService.getInformationObjectTypeUUID(
                zaaktypeUUID,
                templateGroupId,
                templateId
            )

            then("the information object type UUID is returned") {
                result shouldBe informationObjectTypeUUID
            }
        }
    }

    given("A zaaktype configuration exists but has no persisted SmartDocuments mapping") {
        val zaaktypeUUID = UUID.randomUUID()
        val zaakafhandelParametersId = 1L

        val criteriaBuilder = mockk<CriteriaBuilder>()
        val criteriaQuery = mockk<CriteriaQuery<SmartDocumentsTemplateGroup>>()
        val root = mockk<Root<SmartDocumentsTemplateGroup>>()
        val zaaktypeConfigurationPath = mockk<Path<ZaaktypeConfiguration>>()
        val longPath = mockk<Path<Long>>()
        val parentPath = mockk<Path<SmartDocumentsTemplateGroup>>()
        val equalPredicate = mockk<Predicate>()
        val isNullPredicate = mockk<Predicate>()
        val andPredicate = mockk<Predicate>()
        val zaaktypeConfiguration = mockk<ZaaktypeConfiguration>()
        val typedQuery = mockk<TypedQuery<SmartDocumentsTemplateGroup>>()

        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { criteriaBuilder.createQuery(SmartDocumentsTemplateGroup::class.java) } returns criteriaQuery
        every { criteriaQuery.from(SmartDocumentsTemplateGroup::class.java) } returns root
        every {
            root.get<ZaaktypeConfiguration>("zaaktypeConfiguration")
        } returns zaaktypeConfigurationPath
        every { zaaktypeConfigurationPath.get<Long>("id") } returns longPath
        every { root.get<SmartDocumentsTemplateGroup>("parent") } returns parentPath
        every { criteriaBuilder.equal(longPath, zaakafhandelParametersId) } returns equalPredicate
        every { criteriaBuilder.isNull(parentPath) } returns isNullPredicate
        every { criteriaBuilder.and(equalPredicate, isNullPredicate) } returns andPredicate
        every { criteriaQuery.select(root) } returns criteriaQuery
        every { criteriaQuery.where(andPredicate) } returns criteriaQuery
        every { entityManager.createQuery(criteriaQuery) } returns typedQuery
        every { typedQuery.resultList } returns emptyList()

        every { smartDocumentsService.isEnabled() } returns true
        every {
            zaaktypeConfigurationService.findConfiguration(zaaktypeUUID)
        } returns zaaktypeConfiguration
        every { zaaktypeConfiguration.id } returns zaakafhandelParametersId

        `when`("templates mapping is requested") {
            val mappings = smartDocumentsTemplatesService.getTemplatesMapping(zaaktypeUUID)

            then("it returns an empty set without making a live SmartDocuments call") {
                mappings shouldBe emptySet()
                verify(exactly = 0) { smartDocumentsService.listTemplates() }
            }
        }
    }

    given("A previous zaaktype with a persisted, non-empty SmartDocuments mapping") {
        val previousZaaktypeUuid = UUID.randomUUID()
        val newZaaktypeUuid = UUID.randomUUID()
        val previousZaaktypeConfiguration = mockk<ZaaktypeConfiguration>()
        val newZaaktypeConfiguration = mockk<ZaaktypeConfiguration>()
        val persistedGroup = createSmartDocumentsTemplateGroup()

        val criteriaBuilder = mockk<CriteriaBuilder>(relaxed = true)
        val selectQuery = mockk<CriteriaQuery<SmartDocumentsTemplateGroup>>(relaxed = true)
        val selectRoot = mockk<Root<SmartDocumentsTemplateGroup>>(relaxed = true)
        val selectTypedQuery = mockk<TypedQuery<SmartDocumentsTemplateGroup>>(relaxed = true)
        val deleteQuery = mockk<CriteriaDelete<SmartDocumentsTemplateGroup>>(relaxed = true)
        val deleteRoot = mockk<Root<SmartDocumentsTemplateGroup>>(relaxed = true)
        val deleteExecutableQuery = mockk<Query>(relaxed = true)

        every { entityManager.criteriaBuilder } returns criteriaBuilder

        every { criteriaBuilder.createQuery(SmartDocumentsTemplateGroup::class.java) } returns selectQuery
        every { selectQuery.from(SmartDocumentsTemplateGroup::class.java) } returns selectRoot
        every { selectQuery.select(selectRoot) } returns selectQuery
        every { selectQuery.where(any<Predicate>()) } returns selectQuery
        every { entityManager.createQuery(selectQuery) } returns selectTypedQuery
        every { selectTypedQuery.resultList } returns listOf(persistedGroup)

        every { criteriaBuilder.createCriteriaDelete(SmartDocumentsTemplateGroup::class.java) } returns deleteQuery
        every { deleteQuery.from(SmartDocumentsTemplateGroup::class.java) } returns deleteRoot
        every { deleteQuery.where(any<Predicate>()) } returns deleteQuery
        every { entityManager.createQuery(deleteQuery) } returns deleteExecutableQuery
        every { deleteExecutableQuery.executeUpdate() } returns 1
        every { entityManager.merge(any<SmartDocumentsTemplateGroup>()) } returns persistedGroup

        every { smartDocumentsService.isEnabled() } returns true
        every {
            zaaktypeConfigurationService.findConfiguration(previousZaaktypeUuid)
        } returns previousZaaktypeConfiguration
        every { previousZaaktypeConfiguration.id } returns 1L
        every {
            zaaktypeConfigurationService.findConfiguration(newZaaktypeUuid)
        } returns newZaaktypeConfiguration
        every { newZaaktypeConfiguration.id } returns 2L

        `when`("the template mapping is copied to a new zaaktype") {
            smartDocumentsTemplatesService.copySmartDocumentsTemplateMappings(previousZaaktypeUuid, newZaaktypeUuid)

            then("the persisted mapping is copied without ever making a live SmartDocuments call") {
                verify(exactly = 0) { smartDocumentsService.listTemplates() }
                verify(exactly = 1) { entityManager.merge(any<SmartDocumentsTemplateGroup>()) }
            }
        }
    }

    given("A template mapping whose deletion fails in the database") {
        val zaaktypeUuid = UUID.randomUUID()
        val zaaktypeConfiguration = mockk<ZaaktypeConfiguration>()
        val criteriaBuilder = mockk<CriteriaBuilder>(relaxed = true)
        val deleteQuery = mockk<CriteriaDelete<SmartDocumentsTemplateGroup>>(relaxed = true)
        val deleteRoot = mockk<Root<SmartDocumentsTemplateGroup>>(relaxed = true)
        val deleteExecutableQuery = mockk<Query>()
        val persistenceException = PersistenceException("fakeMessage")
        every { entityManager.criteriaBuilder } returns criteriaBuilder
        every { criteriaBuilder.createCriteriaDelete(SmartDocumentsTemplateGroup::class.java) } returns deleteQuery
        every { deleteQuery.from(SmartDocumentsTemplateGroup::class.java) } returns deleteRoot
        every { deleteQuery.where(any<Predicate>()) } returns deleteQuery
        every { entityManager.createQuery(deleteQuery) } returns deleteExecutableQuery
        every { deleteExecutableQuery.executeUpdate() } throws persistenceException
        every { zaaktypeConfigurationService.findConfiguration(zaaktypeUuid) } returns zaaktypeConfiguration
        every { zaaktypeConfiguration.id } returns 1L

        `when`("the template mapping is deleted") {
            val exception = shouldThrow<PersistenceException> {
                smartDocumentsTemplatesService.deleteTemplateMapping(zaaktypeUuid)
            }

            then("the database failure is thrown again") {
                exception shouldBe persistenceException
            }
        }
    }

    given("No zaaktype configuration exists for the given UUID") {
        val unknownUUID = UUID.randomUUID()

        every { zaaktypeConfigurationService.findConfiguration(unknownUUID) } returns null

        `when`("store templates mapping is called") {
            val exception = shouldThrow<RequestedZaaktypeConfigurationNotFoundException> {
                smartDocumentsTemplatesService.storeTemplatesMapping(emptySet(), unknownUUID)
            }

            then("the caller is told that the requested zaaktype has no configuration, and no mapping is deleted or stored") {
                exception.message shouldBe "No zaaktype configuration found for zaaktype UUID '$unknownUUID'"
                verify(exactly = 0) {
                    entityManager.createQuery(any<CriteriaDelete<SmartDocumentsTemplateGroup>>())
                    entityManager.merge(any<SmartDocumentsTemplateGroup>())
                }
            }
        }
    }

    given("SmartDocuments is enabled but no zaaktype configuration exists") {
        val zaaktypeUUID = UUID.randomUUID()
        every { smartDocumentsService.isEnabled() } returns true
        every { zaaktypeConfigurationService.findConfiguration(zaaktypeUUID) } returns null

        `when`("templates mapping is requested") {
            val mappings = smartDocumentsTemplatesService.getTemplatesMapping(zaaktypeUUID)

            then("it returns an empty set") {
                mappings shouldBe emptySet()
            }
        }
    }

    given("SmartDocuments is disabled") {
        every { smartDocumentsService.isEnabled() } returns false

        `when`("templates are listed") {
            val templates = smartDocumentsTemplatesService.listTemplates()

            then("it returns an empty set") {
                templates shouldBe emptySet()
            }
        }

        `when`("template names are listed") {
            val templateNames = smartDocumentsTemplatesService.listGroupTemplateNames(
                listOf("Dimpact")
            )

            then("it should return a list of template names") {
                templateNames shouldBe emptyList()
            }
        }

        `when`("mapping is listed") {
            val mappings = smartDocumentsTemplatesService.getTemplatesMapping(UUID.randomUUID())

            then("it returns an empty set") {
                mappings shouldBe emptySet()
            }
        }
    }
})
