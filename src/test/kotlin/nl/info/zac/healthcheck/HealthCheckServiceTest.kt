/*
 * SPDX-FileCopyrightText: 2025, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.healthcheck

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import nl.info.client.zgw.shared.ZgwApiService.Companion.ROLTYPE_OMSCHRIJVING_BEHANDELAAR
import nl.info.client.zgw.shared.ZgwApiService.Companion.ROLTYPE_OMSCHRIJVING_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createBesluitType
import nl.info.client.zgw.ztc.model.createBrondatumArchiefprocedure
import nl.info.client.zgw.ztc.model.createEigenschap
import nl.info.client.zgw.ztc.model.createInformatieObjectType
import nl.info.client.zgw.ztc.model.createResultaatType
import nl.info.client.zgw.ztc.model.createRolType
import nl.info.client.zgw.ztc.model.createStatusType
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.client.zgw.ztc.model.generated.AfleidingswijzeEnum
import nl.info.client.zgw.ztc.model.generated.OmschrijvingGeneriekEnum
import nl.info.zac.admin.ReferenceTableService
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.admin.model.createZaaktypeBpmnConfiguration
import nl.info.zac.admin.model.createZaaktypeCmmnConfiguration
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.time.ZacTime
import java.net.URI
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

class HealthCheckServiceTest : BehaviorSpec({

    afterEach {
        checkUnnecessaryStub()
    }

    afterSpec {
        unmockkObject(ZacTime)
    }

    @Suppress("UNCHECKED_CAST")
    given(
        """A zaaktype bound to BPMN, a zaaktype bound to CMMN, a concept zaaktype and an expired zaaktype in the list
        of zaaktypes valid today that the ZTC returns"""
    ) {
        val catalogusURI = URI("https://example.com/catalogs/${UUID.randomUUID()}")
        val ztcClientService = mockk<ZtcClientService>(relaxed = true)
        val configurationService = mockk<ConfigurationService>()
        val zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
        val healthCheckService = HealthCheckService(
            branchName = Optional.of("dev") as Optional<String?>,
            commitHash = Optional.of("hash") as Optional<String?>,
            versionNumber = Optional.of("0.0.0") as Optional<String?>,
            referenceTableService = mockk<ReferenceTableService>(),
            brpInstellingenCheck = mockk<BrpInstellingenCheck>(relaxed = true),
            ztcClientService = ztcClientService,
            configurationService = configurationService,
            zaaktypeConfigurationService = zaaktypeConfigurationService
        )
        val bpmnZaaktype = createZaakType()
        val cmmnZaaktype = createZaakType()
        val fakeToday = LocalDate.of(2026, 3, 10)
        mockkObject(ZacTime)
        every { ZacTime.today(any()) } returns fakeToday
        val conceptZaaktype = createZaakType(concept = true)
        val expiredZaaktype = createZaakType(
            beginGeldigheid = fakeToday.minusYears(2),
            eindeGeldigheid = fakeToday.minusYears(1)
        )
        every { configurationService.readDefaultCatalogusURI() } returns catalogusURI
        every {
            ztcClientService.listZaaktypen(catalogusURI, fakeToday)
        } returns listOf(bpmnZaaktype, cmmnZaaktype, conceptZaaktype, expiredZaaktype)
        every {
            zaaktypeConfigurationService.findConfiguration(bpmnZaaktype.url.extractUuid())
        } returns createZaaktypeBpmnConfiguration(zaaktypeUUID = bpmnZaaktype.url.extractUuid())
        every {
            zaaktypeConfigurationService.findConfiguration(cmmnZaaktype.url.extractUuid())
        } returns createZaaktypeCmmnConfiguration(zaaktypeUUID = cmmnZaaktype.url.extractUuid())
        listOf(conceptZaaktype, expiredZaaktype).forEach {
            every { zaaktypeConfigurationService.findConfiguration(it.url.extractUuid()) } returns null
        }

        `when`("controleerZaaktypes is called") {
            val zaaktypeInrichtingschecks = healthCheckService.controleerZaaktypes()

            then(
                """every zaaktype that is not bound to BPMN is checked, without a filter on publicatiestatus or
                geldigheid, because the ZTC decides on those"""
            ) {
                zaaktypeInrichtingschecks.map { it.zaaktype } shouldContainExactly
                    listOf(cmmnZaaktype, conceptZaaktype, expiredZaaktype)
                verify(exactly = 0) { ztcClientService.readStatustypen(bpmnZaaktype.url) }
            }

            and("no zaaktype is read again from the catalogue") {
                verify(exactly = 0) { ztcClientService.readZaaktype(any<URI>()) }
                verify(exactly = 0) { ztcClientService.readZaaktype(any<UUID>()) }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    given("A zaaktype with CMMN configuration, two initiator role types and invalid BRP parameters") {
        val branchName = Optional.of("dev") as Optional<String?>
        val commitHash = Optional.of("hash") as Optional<String?>
        val versionNumber = Optional.of("0.0.0") as Optional<String?>
        val zaaktypeUuid = UUID.randomUUID()
        val zaaktypeUri = URI("https://example.com/zaaktype/$zaaktypeUuid")

        val referenceTableService = mockk<ReferenceTableService>()
        val brpInstellingenCheck = mockk<BrpInstellingenCheck>()
        val ztcClientService = mockk<ZtcClientService>()

        val healthCheckService = HealthCheckService(
            branchName = branchName,
            commitHash = commitHash,
            versionNumber = versionNumber,
            referenceTableService = referenceTableService,
            brpInstellingenCheck = brpInstellingenCheck,
            ztcClientService = ztcClientService,
            configurationService = mockk<ConfigurationService>(),
            zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
        )

        val zaaktype = createZaakType(zaaktypeUri)
        val zaaktypeConfiguration = createZaaktypeCmmnConfiguration(groupId = "fakeGroupId")
        every {
            ztcClientService.readStatustypen(zaaktypeUri)
        } returns listOf(
            createStatusType(volgnummer = 1, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_INTAKE),
            createStatusType(volgnummer = 2, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_IN_BEHANDELING),
            createStatusType(volgnummer = 3, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_HEROPEND),
            createStatusType(
                volgnummer = 4,
                omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE
            ),
            createStatusType(volgnummer = 5, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AFGEROND),
        )
        every {
            ztcClientService.readResultaattypen(zaaktypeUri)
        } returns listOf(createResultaatType(brondatumArchiefprocedure = createBrondatumArchiefprocedure()))
        every {
            ztcClientService.readBesluittypen(zaaktypeUri)
        } returns listOf(createBesluitType())
        every {
            ztcClientService.listRoltypen(zaaktypeUri)
        } returns listOf(
            createRolType(omschrijving = ROLTYPE_OMSCHRIJVING_BEHANDELAAR, omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR),
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.ZAAKCOORDINATOR),
            // Two initiator roles
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR),
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR)
        )
        every {
            ztcClientService.readInformatieobjecttypen(zaaktypeUri)
        } returns listOf(
            createInformatieObjectType(omschrijving = ConfigurationService.INFORMATIEOBJECTTYPE_OMSCHRIJVING_EMAIL)
        )
        every {
            ztcClientService.findEigenschap(zaaktypeUri, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
        } returns null
        every { brpInstellingenCheck.isBrpInstellingenCorrect() } returns false

        `when`("controleerZaaktype is called") {
            val zaaktypeInrichtingscheck = healthCheckService.controleerZaaktype(zaaktype, zaaktypeConfiguration)

            then("the zaaktype is not read again from the catalogue") {
                verify(exactly = 0) { ztcClientService.readZaaktype(any<URI>()) }
                verify(exactly = 0) { ztcClientService.readZaaktype(any<UUID>()) }
            }

            then("The zaaktypeInrichtingscheck is invalid") {
                zaaktypeInrichtingscheck.isValide shouldBe false
            }

            then("The reason for the invalidity is reported") {
                with(zaaktypeInrichtingscheck) {
                    isStatustypeIntakeAanwezig shouldBe true
                    isStatustypeInBehandelingAanwezig shouldBe true
                    isStatustypeHeropendAanwezig shouldBe true
                    isStatustypeAanvullendeInformatieVereist shouldBe true
                    isStatustypeAfgerondAanwezig shouldBe true
                    isStatustypeAfgerondLaatsteVolgnummer shouldBe true
                    isResultaattypeAanwezig shouldBe true
                    aantalInitiatorroltypen shouldBe 2
                    aantalBehandelaarroltypen shouldBe 1
                    isRolOverigeAanwezig shouldBe true
                    isInformatieobjecttypeEmailAanwezig shouldBe true
                    isBesluittypeAanwezig shouldBe true
                    resultaattypesMetVerplichtBesluit shouldBe arrayOf("fakeOmschrijving")
                    isZaakafhandelParametersValide shouldBe true
                    isBrpInstellingenCorrect shouldBe false
                    isZaakspecifiekeAutorisatieEigenschapAanwezig shouldBe false
                    isZaakspecifiekeAutorisatieRoltypeAanwezig shouldBe false
                    hasWaarschuwingen shouldBe false
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    given("A valid zaaktype with BPMN configuration") {
        val branchName = Optional.of("dev") as Optional<String?>
        val commitHash = Optional.of("hash") as Optional<String?>
        val versionNumber = Optional.of("0.0.0") as Optional<String?>
        val zaaktypeUuid = UUID.randomUUID()
        val zaaktypeUri = URI("https://example.com/zaaktype/$zaaktypeUuid")

        val referenceTableService = mockk<ReferenceTableService>()
        val brpInstellingenCheck = mockk<BrpInstellingenCheck>()
        val ztcClientService = mockk<ZtcClientService>()

        val healthCheckService = HealthCheckService(
            branchName = branchName,
            commitHash = commitHash,
            versionNumber = versionNumber,
            referenceTableService = referenceTableService,
            brpInstellingenCheck = brpInstellingenCheck,
            ztcClientService = ztcClientService,
            configurationService = mockk<ConfigurationService>(),
            zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
        )

        val zaaktype = createZaakType(zaaktypeUri)
        val zaaktypeConfiguration = createZaaktypeBpmnConfiguration(groupId = "fakeGroupId")
        every {
            ztcClientService.readStatustypen(zaaktypeUri)
        } returns listOf(
            createStatusType(volgnummer = 1, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_INTAKE),
            createStatusType(volgnummer = 2, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_IN_BEHANDELING),
            createStatusType(volgnummer = 3, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_HEROPEND),
            createStatusType(
                volgnummer = 4,
                omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE
            ),
            createStatusType(volgnummer = 5, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AFGEROND),
        )
        every {
            ztcClientService.readResultaattypen(zaaktypeUri)
        } returns listOf(createResultaatType(brondatumArchiefprocedure = createBrondatumArchiefprocedure()))
        every {
            ztcClientService.readBesluittypen(zaaktypeUri)
        } returns listOf(createBesluitType())
        every {
            ztcClientService.listRoltypen(zaaktypeUri)
        } returns listOf(
            createRolType(omschrijving = ROLTYPE_OMSCHRIJVING_BEHANDELAAR, omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR),
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.ZAAKCOORDINATOR),
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR),
        )
        every {
            ztcClientService.readInformatieobjecttypen(zaaktypeUri)
        } returns listOf(
            createInformatieObjectType(omschrijving = ConfigurationService.INFORMATIEOBJECTTYPE_OMSCHRIJVING_EMAIL)
        )
        every {
            ztcClientService.findEigenschap(zaaktypeUri, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
        } returns null
        every { brpInstellingenCheck.isBrpInstellingenCorrect() } returns true

        `when`("controleerZaaktype is called") {
            val zaaktypeInrichtingscheck = healthCheckService.controleerZaaktype(zaaktype, zaaktypeConfiguration)

            then("the zaaktype is not read again from the catalogue") {
                verify(exactly = 0) { ztcClientService.readZaaktype(any<URI>()) }
                verify(exactly = 0) { ztcClientService.readZaaktype(any<UUID>()) }
            }

            then("The zaaktypeInrichtingscheck is valid") {
                zaaktypeInrichtingscheck.isValide shouldBe true
            }

            then("All flags indicate a valid zaaktype") {
                with(zaaktypeInrichtingscheck) {
                    isStatustypeIntakeAanwezig shouldBe true
                    isStatustypeInBehandelingAanwezig shouldBe true
                    isStatustypeHeropendAanwezig shouldBe true
                    isStatustypeAanvullendeInformatieVereist shouldBe true
                    isStatustypeAfgerondAanwezig shouldBe true
                    isStatustypeAfgerondLaatsteVolgnummer shouldBe true
                    isResultaattypeAanwezig shouldBe true
                    aantalInitiatorroltypen shouldBe 1
                    aantalBehandelaarroltypen shouldBe 1
                    isRolOverigeAanwezig shouldBe true
                    isInformatieobjecttypeEmailAanwezig shouldBe true
                    isBesluittypeAanwezig shouldBe true
                    resultaattypesMetVerplichtBesluit shouldBe arrayOf("fakeOmschrijving")
                    isZaakafhandelParametersValide shouldBe true
                    isBrpInstellingenCorrect shouldBe true
                    isZaakspecifiekeAutorisatieEigenschapAanwezig shouldBe false
                    isZaakspecifiekeAutorisatieRoltypeAanwezig shouldBe false
                    hasWaarschuwingen shouldBe false
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    given("A zaaktype with the zaakspecifieke autorisatie eigenschap and both behandelaar roltypen") {
        val branchName = Optional.of("dev") as Optional<String?>
        val commitHash = Optional.of("hash") as Optional<String?>
        val versionNumber = Optional.of("0.0.0") as Optional<String?>
        val zaaktypeUuid = UUID.randomUUID()
        val zaaktypeUri = URI("https://example.com/zaaktype/$zaaktypeUuid")

        val referenceTableService = mockk<ReferenceTableService>()
        val brpInstellingenCheck = mockk<BrpInstellingenCheck>()
        val ztcClientService = mockk<ZtcClientService>()

        val healthCheckService = HealthCheckService(
            branchName = branchName,
            commitHash = commitHash,
            versionNumber = versionNumber,
            referenceTableService = referenceTableService,
            brpInstellingenCheck = brpInstellingenCheck,
            ztcClientService = ztcClientService,
            configurationService = mockk<ConfigurationService>(),
            zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
        )

        val zaaktype = createZaakType(zaaktypeUri)
        val zaaktypeConfiguration = createZaaktypeCmmnConfiguration(groupId = "fakeGroupId")
        every {
            ztcClientService.readStatustypen(zaaktypeUri)
        } returns listOf(
            createStatusType(volgnummer = 1, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_INTAKE),
            createStatusType(volgnummer = 2, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_IN_BEHANDELING),
            createStatusType(volgnummer = 3, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_HEROPEND),
            createStatusType(
                volgnummer = 4,
                omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE
            ),
            createStatusType(volgnummer = 5, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AFGEROND),
        )
        every {
            ztcClientService.readResultaattypen(zaaktypeUri)
        } returns listOf(createResultaatType(brondatumArchiefprocedure = createBrondatumArchiefprocedure()))
        every {
            ztcClientService.readBesluittypen(zaaktypeUri)
        } returns listOf(createBesluitType())
        every {
            ztcClientService.listRoltypen(zaaktypeUri)
        } returns listOf(
            createRolType(
                omschrijving = ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
            ),
            createRolType(
                omschrijving = ROLTYPE_OMSCHRIJVING_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER,
                omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
            ),
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.ZAAKCOORDINATOR),
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR)
        )
        every {
            ztcClientService.readInformatieobjecttypen(zaaktypeUri)
        } returns listOf(
            createInformatieObjectType(omschrijving = ConfigurationService.INFORMATIEOBJECTTYPE_OMSCHRIJVING_EMAIL)
        )
        every {
            ztcClientService.findEigenschap(zaaktypeUri, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
        } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, zaaktype = zaaktypeUri)
        every { brpInstellingenCheck.isBrpInstellingenCorrect() } returns true

        `when`("controleerZaaktype is called") {
            val zaaktypeInrichtingscheck = healthCheckService.controleerZaaktype(zaaktype, zaaktypeConfiguration)

            then("the zaaktype is not read again from the catalogue") {
                verify(exactly = 0) { ztcClientService.readZaaktype(any<URI>()) }
                verify(exactly = 0) { ztcClientService.readZaaktype(any<UUID>()) }
            }

            then("both zaakspecifieke autorisatie flags are set") {
                with(zaaktypeInrichtingscheck) {
                    isZaakspecifiekeAutorisatieEigenschapAanwezig shouldBe true
                    isZaakspecifiekeAutorisatieRoltypeAanwezig shouldBe true
                }
            }
            and("no warning is reported") {
                zaaktypeInrichtingscheck.hasWaarschuwingen shouldBe false
            }
            and("the zaakspecifiek geautoriseerde medewerker roltype is not counted as a behandelaar roltype") {
                zaaktypeInrichtingscheck.aantalBehandelaarroltypen shouldBe 1
            }
            and("the zaaktypeInrichtingscheck is valid") {
                zaaktypeInrichtingscheck.isValide shouldBe true
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    given("A zaaktype with the zaakspecifieke autorisatie eigenschap but without the matching roltype") {
        val branchName = Optional.of("dev") as Optional<String?>
        val commitHash = Optional.of("hash") as Optional<String?>
        val versionNumber = Optional.of("0.0.0") as Optional<String?>
        val zaaktypeUuid = UUID.randomUUID()
        val zaaktypeUri = URI("https://example.com/zaaktype/$zaaktypeUuid")

        val referenceTableService = mockk<ReferenceTableService>()
        val brpInstellingenCheck = mockk<BrpInstellingenCheck>()
        val ztcClientService = mockk<ZtcClientService>()

        val healthCheckService = HealthCheckService(
            branchName = branchName,
            commitHash = commitHash,
            versionNumber = versionNumber,
            referenceTableService = referenceTableService,
            brpInstellingenCheck = brpInstellingenCheck,
            ztcClientService = ztcClientService,
            configurationService = mockk<ConfigurationService>(),
            zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
        )

        val zaaktype = createZaakType(zaaktypeUri)
        val zaaktypeConfiguration = createZaaktypeCmmnConfiguration(groupId = "fakeGroupId")
        every {
            ztcClientService.readStatustypen(zaaktypeUri)
        } returns listOf(
            createStatusType(volgnummer = 1, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_INTAKE),
            createStatusType(volgnummer = 2, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_IN_BEHANDELING),
            createStatusType(volgnummer = 3, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_HEROPEND),
            createStatusType(
                volgnummer = 4,
                omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE
            ),
            createStatusType(volgnummer = 5, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AFGEROND),
        )
        every {
            ztcClientService.readResultaattypen(zaaktypeUri)
        } returns listOf(createResultaatType(brondatumArchiefprocedure = createBrondatumArchiefprocedure()))
        every {
            ztcClientService.readBesluittypen(zaaktypeUri)
        } returns listOf(createBesluitType())
        every {
            ztcClientService.listRoltypen(zaaktypeUri)
        } returns listOf(
            createRolType(
                omschrijving = ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
            ),
            createRolType(
                omschrijving = "fakeOtherBehandelaarOmschrijving",
                omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
            ),
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.ZAAKCOORDINATOR),
            createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR)
        )
        every {
            ztcClientService.readInformatieobjecttypen(zaaktypeUri)
        } returns listOf(
            createInformatieObjectType(omschrijving = ConfigurationService.INFORMATIEOBJECTTYPE_OMSCHRIJVING_EMAIL)
        )
        every {
            ztcClientService.findEigenschap(zaaktypeUri, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
        } returns createEigenschap(naam = ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD, zaaktype = zaaktypeUri)
        every { brpInstellingenCheck.isBrpInstellingenCorrect() } returns true

        `when`("controleerZaaktype is called") {
            val zaaktypeInrichtingscheck = healthCheckService.controleerZaaktype(zaaktype, zaaktypeConfiguration)

            then("the zaaktype is not read again from the catalogue") {
                verify(exactly = 0) { ztcClientService.readZaaktype(any<URI>()) }
                verify(exactly = 0) { ztcClientService.readZaaktype(any<UUID>()) }
            }

            then("only the eigenschap flag is set") {
                with(zaaktypeInrichtingscheck) {
                    isZaakspecifiekeAutorisatieEigenschapAanwezig shouldBe true
                    isZaakspecifiekeAutorisatieRoltypeAanwezig shouldBe false
                }
            }
            and("a warning is reported") {
                zaaktypeInrichtingscheck.hasWaarschuwingen shouldBe true
            }
            and("the roltype with another omschrijving is not counted as a behandelaar roltype") {
                zaaktypeInrichtingscheck.aantalBehandelaarroltypen shouldBe 1
            }
            and("the zaaktypeInrichtingscheck is still valid") {
                zaaktypeInrichtingscheck.isValide shouldBe true
            }
        }
    }

    data class BrondatumCase(
        val description: String,
        val afleidingswijzen: List<AfleidingswijzeEnum>,
        val expectedOmschrijvingen: List<String>
    )

    listOf(
        BrondatumCase(
            "a resultaattype with afleidingswijze ander_datumkenmerk",
            listOf(AfleidingswijzeEnum.ANDER_DATUMKENMERK),
            listOf("fakeOmschrijving0")
        ),
        BrondatumCase(
            "a resultaattype with afleidingswijze zaakobject",
            listOf(AfleidingswijzeEnum.ZAAKOBJECT),
            listOf("fakeOmschrijving0")
        ),
        BrondatumCase(
            "two resultaattypes with an unsupported afleidingswijze and one with a supported one",
            listOf(
                AfleidingswijzeEnum.ANDER_DATUMKENMERK,
                AfleidingswijzeEnum.EIGENSCHAP,
                AfleidingswijzeEnum.ZAAKOBJECT
            ),
            listOf("fakeOmschrijving0", "fakeOmschrijving2")
        ),
        BrondatumCase(
            "resultaattypes that only have supported afleidingswijzen",
            listOf(
                AfleidingswijzeEnum.EIGENSCHAP,
                AfleidingswijzeEnum.INGANGSDATUM_BESLUIT,
                AfleidingswijzeEnum.VERVALDATUM_BESLUIT,
                AfleidingswijzeEnum.HOOFDZAAK,
                AfleidingswijzeEnum.AFGEHANDELD
            ),
            emptyList()
        )
    ).forEach { brondatumCase ->
        @Suppress("UNCHECKED_CAST")
        given("A CMMN zaaktype that is otherwise valid with ${brondatumCase.description}") {
            val zaaktypeUuid = UUID.randomUUID()
            val zaaktypeUri = URI("https://example.com/zaaktype/$zaaktypeUuid")
            val referenceTableService = mockk<ReferenceTableService>()
            val brpInstellingenCheck = mockk<BrpInstellingenCheck>()
            val ztcClientService = mockk<ZtcClientService>()
            val healthCheckService = HealthCheckService(
                branchName = Optional.of("dev") as Optional<String?>,
                commitHash = Optional.of("hash") as Optional<String?>,
                versionNumber = Optional.of("0.0.0") as Optional<String?>,
                referenceTableService = referenceTableService,
                brpInstellingenCheck = brpInstellingenCheck,
                ztcClientService = ztcClientService,
                configurationService = mockk<ConfigurationService>(),
                zaaktypeConfigurationService = mockk<ZaaktypeConfigurationService>()
            )

            val zaaktype = createZaakType(zaaktypeUri)
            val zaaktypeConfiguration = createZaaktypeCmmnConfiguration(groupId = "fakeGroupId")
            every {
                ztcClientService.readStatustypen(zaaktypeUri)
            } returns listOf(
                createStatusType(volgnummer = 1, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_INTAKE),
                createStatusType(
                    volgnummer = 2,
                    omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_IN_BEHANDELING
                ),
                createStatusType(volgnummer = 3, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_HEROPEND),
                createStatusType(
                    volgnummer = 4,
                    omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE
                ),
                createStatusType(volgnummer = 5, omschrijving = ConfigurationService.STATUSTYPE_OMSCHRIJVING_AFGEROND),
            )
            every {
                ztcClientService.readResultaattypen(zaaktypeUri)
            } returns brondatumCase.afleidingswijzen.mapIndexed { index, afleidingswijze ->
                createResultaatType(
                    omschrijving = "fakeOmschrijving$index",
                    brondatumArchiefprocedure = createBrondatumArchiefprocedure(afleidingswijze = afleidingswijze)
                )
            }
            every { ztcClientService.readBesluittypen(zaaktypeUri) } returns listOf(createBesluitType())
            every {
                ztcClientService.listRoltypen(zaaktypeUri)
            } returns listOf(
                createRolType(
                    omschrijving = ROLTYPE_OMSCHRIJVING_BEHANDELAAR,
                    omschrijvingGeneriek = OmschrijvingGeneriekEnum.BEHANDELAAR
                ),
                createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.ZAAKCOORDINATOR),
                createRolType(omschrijvingGeneriek = OmschrijvingGeneriekEnum.INITIATOR)
            )
            every {
                ztcClientService.readInformatieobjecttypen(zaaktypeUri)
            } returns listOf(
                createInformatieObjectType(omschrijving = ConfigurationService.INFORMATIEOBJECTTYPE_OMSCHRIJVING_EMAIL)
            )
            every {
                ztcClientService.findEigenschap(zaaktypeUri, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD)
            } returns null
            every { brpInstellingenCheck.isBrpInstellingenCorrect() } returns true

            `when`("controleerZaaktype is called") {
                val zaaktypeInrichtingscheck = healthCheckService.controleerZaaktype(zaaktype, zaaktypeConfiguration)

                then("the zaaktype is not read again from the catalogue") {
                    verify(exactly = 0) { ztcClientService.readZaaktype(any<URI>()) }
                    verify(exactly = 0) { ztcClientService.readZaaktype(any<UUID>()) }
                }

                then("the omschrijving of each resultaattype with an unsupported afleidingswijze is reported") {
                    zaaktypeInrichtingscheck.resultaattypesMetNietOndersteundeBrondatum shouldBe
                        brondatumCase.expectedOmschrijvingen
                }
                and("the zaaktypeInrichtingscheck is valid only when nothing is reported") {
                    zaaktypeInrichtingscheck.isValide shouldBe brondatumCase.expectedOmschrijvingen.isEmpty()
                }
            }
        }
    }
})
