/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.app.admin.converter

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import jakarta.json.bind.JsonbBuilder
import nl.info.client.zgw.ztc.model.createResultaatType
import nl.info.zac.admin.ResultaattypeReferenceService
import nl.info.zac.admin.ZaaktypeConfigurationBeheerService
import nl.info.zac.admin.model.ProcessEngine
import nl.info.zac.admin.model.ZaakafhandelparametersStatusMailOption
import nl.info.zac.admin.model.ZaaktypeConfiguration
import nl.info.zac.admin.model.createAutomaticEmailConfirmation
import nl.info.zac.admin.model.createZaaktypeBpmnConfiguration
import nl.info.zac.admin.model.createZaaktypeBrpParameters
import nl.info.zac.admin.model.createZaaktypeCmmnConfiguration
import nl.info.zac.admin.model.createZaaktypeCompletionParameters
import nl.info.zac.app.admin.model.RestAutomaticEmailConfirmation
import nl.info.zac.app.admin.model.RestHumanTaskParameters
import nl.info.zac.app.admin.model.RestSmartDocuments
import nl.info.zac.app.admin.model.RestZaaktypeConfiguration
import nl.info.zac.app.admin.model.createRestProcessDefinition
import nl.info.zac.app.admin.model.createRestResultaattype
import nl.info.zac.app.admin.model.createRestZaakbeeindigParameter
import nl.info.zac.app.admin.model.createRestZaaktypeConfiguration
import nl.info.zac.app.admin.model.createRestZaaktypeOverzicht
import nl.info.zac.app.zaak.model.toRestResultaatType
import nl.info.zac.time.ZacTime
import java.time.ZonedDateTime
import java.util.UUID

class RestZaaktypeConfigurationConverterToZaaktypeConfigurationTest : BehaviorSpec({
    val processDefinitionConverter = mockk<RestProcessDefinitionConverter>()
    val zaakbeeindigParameterConverter = mockk<RestZaakbeeindigParameterConverter>()
    val restHumanTaskParametersConverter = mockk<RestHumanTaskParametersConverter>()
    val zaaktypeConfigurationBeheerService = mockk<ZaaktypeConfigurationBeheerService>()
    val resultaattypeReferenceService = mockk<ResultaattypeReferenceService>()
    val restZaaktypeConfigurationConverter = RestZaaktypeConfigurationConverter(
        processDefinitionConverter = processDefinitionConverter,
        zaakbeeindigParameterConverter = zaakbeeindigParameterConverter,
        humanTaskParametersConverter = restHumanTaskParametersConverter,
        ztcClientService = mockk(),
        resultaattypeReferenceService = resultaattypeReferenceService,
        zaaktypeConfigurationBeheerService = zaaktypeConfigurationBeheerService,
        smartDocumentsService = mockk(),
        zaakspecifiekeAutorisatieService = mockk()
    )

    val restCaseDefinition = createRestProcessDefinition(key = "fakeCaseKey", naam = "fakeCaseName")

    afterEach {
        checkUnnecessaryStub()
    }

    given("RestZaakafhandelParameters CMMN with minimal content") {
        val restResultType = createResultaatType().toRestResultaatType()
        val restZaakafhandelParameters = createRestZaaktypeConfiguration().apply {
            processDefinition = createRestProcessDefinition(key = "fakeCaseDefinitionKey")
            zaakNietOntvankelijkResultaattype = restResultType
        }
        val zaaktypeCmmnConfiguration = createZaaktypeCmmnConfiguration()
        every {
            zaaktypeConfigurationBeheerService.findConfiguration(restZaakafhandelParameters.zaaktype.uuid)
        } returns zaaktypeCmmnConfiguration
        every {
            with(restHumanTaskParametersConverter) { any<List<RestHumanTaskParameters>>().toZaaktypeCmmnHumantaskParameters() }
        } returns emptyList()
        every { resultaattypeReferenceService.readOmschrijving(restResultType.id) } returns "fakeNietOntvankelijk"
        every { zaakbeeindigParameterConverter.toZaaktypeCompletionParameters(any()) } returns emptyList()
        every { processDefinitionConverter.toRestProcessDefinition(any(), true) } returns restCaseDefinition

        `when`("converted to DB model representation") {
            val zaaktypeCmmnConfiguration = restZaaktypeConfigurationConverter.toZaaktypeConfiguration(
                restZaakafhandelParameters
            )

            then("the created object is correct") {
                with(zaaktypeCmmnConfiguration) {
                    id shouldBe restZaakafhandelParameters.id
                    zaaktypeUuid shouldBe restZaakafhandelParameters.zaaktype.uuid
                    zaaktypeOmschrijving shouldBe "fakeOmschrijving"
                    processBinding?.processEngine shouldBe ProcessEngine.CMMN
                    processBinding?.definitionKey shouldBe "fakeCaseDefinitionKey"
                    groepID shouldBe "fakeGroupId"
                    defaultBehandelaarId shouldBe null
                    einddatumGeplandWaarschuwing shouldBe null
                    uiterlijkeEinddatumAfdoeningWaarschuwing shouldBe null
                    nietOntvankelijkResultaattypeOmschrijving shouldBe "fakeNietOntvankelijk"
                    creatiedatum shouldNotBe null
                    cmmnExtension?.intakeMail shouldBe "BESCHIKBAAR_UIT"
                    cmmnExtension?.afrondenMail shouldBe "BESCHIKBAAR_UIT"
                    productaanvraagtype shouldBe null
                    isSmartDocumentsEnabled shouldBe false
                }
            }
        }
    }

    given("a stored configuration and a request that sends another creatiedatum") {
        val zaaktypeUuid = UUID.randomUUID()
        val storedCreatiedatum = ZonedDateTime.of(2025, 3, 1, 9, 30, 0, 0, ZacTime.ZONE)
        val storedConfiguration = createZaaktypeBpmnConfiguration(zaaktypeUUID = zaaktypeUuid).apply {
            creatiedatum = storedCreatiedatum
        }
        val restZaaktypeConfiguration = JsonbBuilder.create().fromJson(
            """
            {
              "zaaktype": { "uuid": "$zaaktypeUuid", "omschrijving": "fakeOmschrijving" },
              "processDefinition": { "processEngine": "BPMN", "key": "fakeBpmnProcessDefinitionKey" },
              "defaultGroepId": "fakeGroupId",
              "creatiedatum": "2000-01-01T00:00:00+01:00",
              "smartDocuments": { "isEnabledGlobally": false, "isEnabledForZaaktype": false }
            }
            """.trimIndent(),
            RestZaaktypeConfiguration::class.java
        )
        every { zaaktypeConfigurationBeheerService.findConfiguration(zaaktypeUuid) } returns storedConfiguration

        `when`("converted to DB model representation") {
            val zaaktypeConfiguration = restZaaktypeConfigurationConverter.toZaaktypeConfiguration(
                restZaaktypeConfiguration
            )

            then("the creatiedatum stays the stored one, because the backend sets it and not the client") {
                zaaktypeConfiguration.creatiedatum shouldBe storedCreatiedatum
            }
        }
    }

    given("a request for a zaaktype without a stored configuration that sends a creatiedatum") {
        val zaaktypeUuid = UUID.randomUUID()
        val restZaaktypeConfiguration = JsonbBuilder.create().fromJson(
            """
            {
              "zaaktype": { "uuid": "$zaaktypeUuid", "omschrijving": "fakeOmschrijving" },
              "processDefinition": { "processEngine": "BPMN", "key": "fakeBpmnProcessDefinitionKey" },
              "defaultGroepId": "fakeGroupId",
              "creatiedatum": "2000-01-01T00:00:00+01:00",
              "smartDocuments": { "isEnabledGlobally": false, "isEnabledForZaaktype": false }
            }
            """.trimIndent(),
            RestZaaktypeConfiguration::class.java
        )
        every { zaaktypeConfigurationBeheerService.findConfiguration(zaaktypeUuid) } returns null

        `when`("converted to DB model representation") {
            val zaaktypeConfiguration = restZaaktypeConfigurationConverter.toZaaktypeConfiguration(
                restZaaktypeConfiguration
            )

            then("the creatiedatum is the current time of the backend") {
                zaaktypeConfiguration.creatiedatum!!.toLocalDate() shouldBe ZacTime.today()
            }
        }
    }

    given(
        """
        a stored BPMN configuration with confirmation email parameters and BRP doelbindingen,
        and a request that leaves out every setting that the OpenAPI spec marks optional
        """
    ) {
        val zaaktypeUuid = UUID.randomUUID()
        val storedBrpParameters = createZaaktypeBrpParameters()
        val storedConfiguration = createZaaktypeBpmnConfiguration(
            zaaktypeUUID = zaaktypeUuid,
            zaaktypeBrpParameters = storedBrpParameters
        ).apply {
            zaaktypeEmailParameters = createAutomaticEmailConfirmation(zaaktypeConfiguration = this)
        }
        val storedEmailParameters = storedConfiguration.zaaktypeEmailParameters
        val restZaaktypeConfiguration = JsonbBuilder.create().fromJson(
            """
            {
              "zaaktype": { "uuid": "$zaaktypeUuid", "omschrijving": "fakeOmschrijving" },
              "processDefinition": { "processEngine": "BPMN", "key": "fakeBpmnProcessDefinitionKey" },
              "defaultGroepId": "fakeGroupId",
              "smartDocuments": { "isEnabledGlobally": false, "isEnabledForZaaktype": false }
            }
            """.trimIndent(),
            RestZaaktypeConfiguration::class.java
        )
        every { zaaktypeConfigurationBeheerService.findConfiguration(zaaktypeUuid) } returns storedConfiguration

        `when`("converted to DB model representation") {
            val zaaktypeConfiguration = restZaaktypeConfigurationConverter.toZaaktypeConfiguration(
                restZaaktypeConfiguration
            )

            then("the left-out settings keep their stored values") {
                with(zaaktypeConfiguration) {
                    groepID shouldBe "fakeGroupId"
                    getAutomaticEmailConfirmation() shouldBe storedEmailParameters
                    zaaktypeBrpParameters shouldBe storedBrpParameters
                }
            }
        }
    }

    context("toZaaktypeConfiguration conversion") {
        given("a complete REST zaaktype configuration") {
            val restZaaktypeConfig = RestZaaktypeConfiguration(
                id = 456L,
                zaaktype = createRestZaaktypeOverzicht(),
                processDefinition = createRestProcessDefinition(key = "fakeCaseDefinitionKey"),
                intakeMail = ZaakafhandelparametersStatusMailOption.BESCHIKBAAR_AAN,
                afrondenMail = ZaakafhandelparametersStatusMailOption.BESCHIKBAAR_UIT,
                defaultGroepId = "fakeDefaultGroup",
                defaultBehandelaarId = "fakeBehandelaar",
                productaanvraagtype = "  fakeProductaanvraag  ",
                einddatumGeplandWaarschuwing = 4,
                uiterlijkeEinddatumAfdoeningWaarschuwing = 8,
                zaakNietOntvankelijkResultaattype = createRestResultaattype(),
                zaakbeeindigParameters = listOf(createRestZaakbeeindigParameter()),
                smartDocuments = RestSmartDocuments(isEnabledGlobally = true, isEnabledForZaaktype = true)
            )
            val baseConfig = ZaaktypeConfiguration().apply {
                zaaktypeUuid = restZaaktypeConfig.zaaktype.uuid
            }

            every {
                zaaktypeConfigurationBeheerService.findConfiguration(restZaaktypeConfig.zaaktype.uuid)
            } returns baseConfig
            every {
                with(restHumanTaskParametersConverter) {
                    any<List<RestHumanTaskParameters>>().toZaaktypeCmmnHumantaskParameters()
                }
            } returns emptyList()
            every {
                processDefinitionConverter.toRestProcessDefinition(any(), true)
            } returns createRestProcessDefinition()
            every {
                resultaattypeReferenceService.readOmschrijving(restZaaktypeConfig.zaakNietOntvankelijkResultaattype!!.id)
            } returns "fakeNietOntvankelijk"
            every {
                zaakbeeindigParameterConverter.toZaaktypeCompletionParameters(restZaaktypeConfig.zaakbeeindigParameters)
            } returns listOf(createZaaktypeCompletionParameters(resultaattypeOmschrijving = "fakeToegekend"))

            `when`("converting REST configuration to ZaaktypeConfiguration entity") {
                val entity = restZaaktypeConfigurationConverter.toZaaktypeConfiguration(restZaaktypeConfig)

                then("all properties and CMMN extension parameters are mapped") {
                    entity.id shouldBe 456L
                    entity.zaaktypeUuid shouldBe restZaaktypeConfig.zaaktype.uuid
                    entity.zaaktypeOmschrijving shouldBe restZaaktypeConfig.zaaktype.omschrijving
                    entity.getProcessEngine() shouldBe ProcessEngine.CMMN
                    entity.processBinding?.definitionKey shouldBe "fakeCaseDefinitionKey"
                    entity.groepID shouldBe "fakeDefaultGroup"
                    entity.defaultBehandelaarId shouldBe "fakeBehandelaar"
                    entity.productaanvraagtype shouldBe "fakeProductaanvraag"
                    entity.einddatumGeplandWaarschuwing shouldBe 4
                    entity.uiterlijkeEinddatumAfdoeningWaarschuwing shouldBe 8
                    entity.cmmnExtension?.intakeMail shouldBe "BESCHIKBAAR_AAN"
                    entity.cmmnExtension?.afrondenMail shouldBe "BESCHIKBAAR_UIT"
                }

                and("the resultaattypen are referenced by the omschrijving that ZTC has for their UUID") {
                    entity.nietOntvankelijkResultaattypeOmschrijving shouldBe "fakeNietOntvankelijk"
                    entity.getZaakbeeindigParameters().single().resultaattypeOmschrijving shouldBe "fakeToegekend"
                }
            }
        }

        given("a configuration without CMMN extension, and a CMMN REST configuration without intake or afronden mail") {
            val storedConfiguration = ZaaktypeConfiguration().apply { zaaktypeUuid = UUID.randomUUID() }
            val restZaaktypeConfiguration = createRestZaaktypeConfiguration(
                restZaaktypeOverzicht = createRestZaaktypeOverzicht(uuid = storedConfiguration.zaaktypeUuid),
                restProcessDefinition = createRestProcessDefinition(processEngine = ProcessEngine.CMMN)
            )
            every {
                zaaktypeConfigurationBeheerService.findConfiguration(storedConfiguration.zaaktypeUuid)
            } returns storedConfiguration
            every {
                with(restHumanTaskParametersConverter) {
                    any<List<RestHumanTaskParameters>>().toZaaktypeCmmnHumantaskParameters()
                }
            } returns emptyList()
            every {
                processDefinitionConverter.toRestProcessDefinition(any(), true)
            } returns createRestProcessDefinition()
            every { zaakbeeindigParameterConverter.toZaaktypeCompletionParameters(emptyList()) } returns emptyList()

            `when`("converting REST configuration to ZaaktypeConfiguration entity") {
                val zaaktypeConfiguration = restZaaktypeConfigurationConverter.toZaaktypeConfiguration(
                    restZaaktypeConfiguration
                )

                then("the new CMMN extension has the default intake and afronden mail option BESCHIKBAAR_UIT") {
                    zaaktypeConfiguration.cmmnExtension?.intakeMail shouldBe "BESCHIKBAAR_UIT"
                    zaaktypeConfiguration.cmmnExtension?.afrondenMail shouldBe "BESCHIKBAAR_UIT"
                }
            }
        }

        given("a stored CMMN configuration with intake and afronden mail, and a REST configuration without them") {
            val storedConfiguration = createZaaktypeCmmnConfiguration().apply {
                cmmnExtension?.intakeMail = ZaakafhandelparametersStatusMailOption.BESCHIKBAAR_AAN.name
                cmmnExtension?.afrondenMail = ZaakafhandelparametersStatusMailOption.NIET_BESCHIKBAAR.name
            }
            val restZaaktypeConfiguration = createRestZaaktypeConfiguration(
                restZaaktypeOverzicht = createRestZaaktypeOverzicht(uuid = storedConfiguration.zaaktypeUuid),
                restProcessDefinition = createRestProcessDefinition(
                    processEngine = ProcessEngine.CMMN,
                    key = "fakeCaseDefinitionId"
                )
            )
            every {
                zaaktypeConfigurationBeheerService.findConfiguration(storedConfiguration.zaaktypeUuid)
            } returns storedConfiguration
            every {
                with(restHumanTaskParametersConverter) {
                    any<List<RestHumanTaskParameters>>().toZaaktypeCmmnHumantaskParameters()
                }
            } returns emptyList()
            every {
                processDefinitionConverter.toRestProcessDefinition(any(), true)
            } returns createRestProcessDefinition()
            every { zaakbeeindigParameterConverter.toZaaktypeCompletionParameters(emptyList()) } returns emptyList()

            `when`("converting REST configuration to ZaaktypeConfiguration entity") {
                val zaaktypeConfiguration = restZaaktypeConfigurationConverter.toZaaktypeConfiguration(
                    restZaaktypeConfiguration
                )

                then("the stored intake and afronden mail options are kept") {
                    zaaktypeConfiguration.cmmnExtension?.intakeMail shouldBe "BESCHIKBAAR_AAN"
                    zaaktypeConfiguration.cmmnExtension?.afrondenMail shouldBe "NIET_BESCHIKBAAR"
                }
            }
        }

        given("a stored BPMN configuration, and a BPMN REST configuration for it") {
            val storedConfiguration = createZaaktypeBpmnConfiguration()
            val restZaaktypeConfiguration = createRestZaaktypeConfiguration(
                restZaaktypeOverzicht = createRestZaaktypeOverzicht(uuid = storedConfiguration.zaaktypeUuid),
                restProcessDefinition = createRestProcessDefinition(
                    processEngine = ProcessEngine.BPMN,
                    key = "fakeOtherProcessDefinitionKey"
                )
            ).apply {
                einddatumGeplandWaarschuwing = 5
                uiterlijkeEinddatumAfdoeningWaarschuwing = 2
                intakeMail = ZaakafhandelparametersStatusMailOption.BESCHIKBAAR_AAN
                automaticEmailConfirmation = RestAutomaticEmailConfirmation(templateName = "fakeTemplateName")
            }
            every {
                zaaktypeConfigurationBeheerService.findConfiguration(storedConfiguration.zaaktypeUuid)
            } returns storedConfiguration
            every { zaakbeeindigParameterConverter.toZaaktypeCompletionParameters(emptyList()) } returns emptyList()

            `when`("converting REST configuration to ZaaktypeConfiguration entity") {
                val zaaktypeConfiguration = restZaaktypeConfigurationConverter.toZaaktypeConfiguration(
                    restZaaktypeConfiguration
                )

                then("it is bound to the BPMN process definition, without settings of plan items") {
                    zaaktypeConfiguration.getProcessEngine() shouldBe ProcessEngine.BPMN
                    zaaktypeConfiguration.processBinding?.definitionKey shouldBe "fakeOtherProcessDefinitionKey"
                    zaaktypeConfiguration.cmmnExtension shouldBe null
                }

                and("the deadline warning windows are stored as the payload sets them") {
                    zaaktypeConfiguration.einddatumGeplandWaarschuwing shouldBe 5
                    zaaktypeConfiguration.uiterlijkeEinddatumAfdoeningWaarschuwing shouldBe 2
                }

                and("the confirmation email parameters are stored as the payload sets them") {
                    zaaktypeConfiguration.zaaktypeEmailParameters?.templateName shouldBe "fakeTemplateName"
                }
            }
        }
    }
})
