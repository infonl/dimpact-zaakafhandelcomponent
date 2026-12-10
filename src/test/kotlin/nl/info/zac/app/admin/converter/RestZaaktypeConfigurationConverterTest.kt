/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.app.admin.converter

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createResultaatType
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.admin.ResultaattypeReferenceService
import nl.info.zac.admin.ZaaktypeConfigurationBeheerService
import nl.info.zac.admin.model.ProcessEngine
import nl.info.zac.admin.model.ZaakafhandelparametersStatusMailOption
import nl.info.zac.admin.model.ZaaktypeConfiguration
import nl.info.zac.admin.model.createZaaktypeBpmnConfiguration
import nl.info.zac.admin.model.createZaaktypeCmmnConfiguration
import nl.info.zac.app.admin.model.RestHumanTaskParameters
import nl.info.zac.app.admin.model.RestProcessDefinitionOverzicht
import nl.info.zac.app.admin.model.RestSmartDocuments
import nl.info.zac.app.admin.model.RestZaakAfzender
import nl.info.zac.app.admin.model.RestZaaktypeBeheerOverzicht
import nl.info.zac.app.admin.model.RestZaaktypeConfiguration
import nl.info.zac.app.admin.model.RestZaaktypeConfigurationOverzicht
import nl.info.zac.app.admin.model.createRestProcessDefinition
import nl.info.zac.app.admin.model.createRestZaakbeeindigParameter
import nl.info.zac.app.zaak.model.toRestResultaatType
import nl.info.zac.smartdocuments.SmartDocumentsService
import nl.info.zac.time.ZacTime
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import java.util.UUID

class RestZaaktypeConfigurationConverterTest : BehaviorSpec({
    val processDefinitionConverter = mockk<RestProcessDefinitionConverter>()
    val zaakbeeindigParameterConverter = mockk<RestZaakbeeindigParameterConverter>()
    val restHumanTaskParametersConverter = mockk<RestHumanTaskParametersConverter>()
    val ztcClientService = mockk<ZtcClientService>()
    val zaaktypeConfigurationBeheerService = mockk<ZaaktypeConfigurationBeheerService>()
    val smartDocumentsService = mockk<SmartDocumentsService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()

    val resultaattypeReferenceService = mockk<ResultaattypeReferenceService>()
    val restZaaktypeConfigurationConverter = RestZaaktypeConfigurationConverter(
        processDefinitionConverter = processDefinitionConverter,
        zaakbeeindigParameterConverter = zaakbeeindigParameterConverter,
        humanTaskParametersConverter = restHumanTaskParametersConverter,
        ztcClientService = ztcClientService,
        resultaattypeReferenceService = resultaattypeReferenceService,
        zaaktypeConfigurationBeheerService = zaaktypeConfigurationBeheerService,
        smartDocumentsService = smartDocumentsService,
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService
    )

    val restCaseDefinition = createRestProcessDefinition(key = "fakeCaseKey", naam = "fakeCaseName")

    afterEach {
        checkUnnecessaryStub()
    }

    given("ZaakafhandelParameters CMMN with minimal content") {
        val zaaktypeCmmnConfiguration = createZaaktypeCmmnConfiguration()
        val zaakType = createZaakType().apply {
            beginGeldigheid = ZacTime.today().minusDays(1)
        }
        val resultaatType = createResultaatType()
        val restResultType = resultaatType.toRestResultaatType()
        val restZaakbeeindigParameter = createRestZaakbeeindigParameter(resultaattype = restResultType)

        every { ztcClientService.readZaaktype(zaaktypeCmmnConfiguration.zaaktypeUuid) } returns zaakType
        every {
            resultaattypeReferenceService.findNietOntvankelijkResultaattype(zaaktypeCmmnConfiguration)
        } returns resultaatType
        every {
            zaakbeeindigParameterConverter.convertZaakbeeindigParameters(zaaktypeCmmnConfiguration.getZaakbeeindigParameters())
        } returns listOf(restZaakbeeindigParameter)
        every { smartDocumentsService.isEnabled() } returns true
        every {
            processDefinitionConverter.toRestProcessDefinition(zaaktypeCmmnConfiguration.processBinding!!, true)
        } returns restCaseDefinition
        every {
            restHumanTaskParametersConverter.convertHumanTaskParametersCollection(any(), emptyList())
        } returns emptyList()
        every { zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(zaakType) } returns false

        `when`("converted to REST representation") {
            val restZaakafhandelParameters = restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(
                zaaktypeCmmnConfiguration,
                true
            )

            then("the created object is correct") {
                with(restZaakafhandelParameters) {
                    id shouldBe zaaktypeCmmnConfiguration.id
                    with(zaaktype) {
                        uuid shouldBe zaakType.url.extractUuid()
                        identificatie shouldBe zaakType.identificatie
                        doel shouldBe zaakType.doel
                        omschrijving shouldBe zaakType.omschrijving
                        hasServicenorm shouldBe false
                        versiedatum shouldBe zaakType.versiedatum
                        beginGeldigheid shouldBe zaakType.beginGeldigheid
                        eindeGeldigheid shouldBe zaakType.eindeGeldigheid
                        vertrouwelijkheidaanduiding?.name shouldBe zaakType.vertrouwelijkheidaanduiding?.name
                        isNuGeldig shouldBe true
                    }
                    processDefinition shouldBe restCaseDefinition
                    defaultBehandelaarId shouldBe null
                    defaultGroepId shouldBe null
                    einddatumGeplandWaarschuwing shouldBe null
                    uiterlijkeEinddatumAfdoeningWaarschuwing shouldBe null
                    creatiedatum shouldNotBe null
                    zaakNietOntvankelijkResultaattype shouldBe restResultType
                    productaanvraagtype shouldBe null
                    isValide shouldBe false
                    isZaakspecifiekAutoriseerbaar shouldBe false
                    mailtemplateKoppelingen shouldHaveSize 1
                    zaakbeeindigParameters shouldBe listOf(restZaakbeeindigParameter)
                    zaakAfzenders shouldBe listOf(
                        RestZaakAfzender(id = null, mail = "mail@example.com", replyTo = "replyTo@example.com"),
                        RestZaakAfzender(mail = "GEMEENTE", isSpeciaal = true),
                        RestZaakAfzender(mail = "MEDEWERKER", isSpeciaal = true)
                    )
                    smartDocuments shouldBe RestSmartDocuments(
                        isEnabledGlobally = true,
                        isEnabledForZaaktype = false
                    )
                }
            }

            and("it holds the settings of the plan items of the case definition, with the default status mails") {
                with(restZaakafhandelParameters) {
                    intakeMail shouldBe ZaakafhandelparametersStatusMailOption.BESCHIKBAAR_UIT
                    afrondenMail shouldBe ZaakafhandelparametersStatusMailOption.BESCHIKBAAR_UIT
                    humanTaskParameters shouldBe emptyList()
                    userEventListenerParameters shouldBe emptyList()
                }
            }
        }
    }

    given("ZaakafhandelParameters BPMN with minimal content") {
        val zaaktypeBpmnConfiguration = createZaaktypeBpmnConfiguration()
        val restBpmnProcessDefinition = createRestProcessDefinition(processEngine = ProcessEngine.BPMN)
        val zaakType = createZaakType().apply {
            beginGeldigheid = ZacTime.today().minusDays(1)
        }
        val resultaatType = createResultaatType()
        val restResultType = resultaatType.toRestResultaatType()
        val restZaakbeeindigParameter = createRestZaakbeeindigParameter(resultaattype = restResultType)

        every { ztcClientService.readZaaktype(zaaktypeBpmnConfiguration.zaaktypeUuid) } returns zaakType
        every {
            resultaattypeReferenceService.findNietOntvankelijkResultaattype(zaaktypeBpmnConfiguration)
        } returns resultaatType
        every {
            zaakbeeindigParameterConverter.convertZaakbeeindigParameters(zaaktypeBpmnConfiguration.getZaakbeeindigParameters())
        } returns listOf(restZaakbeeindigParameter)
        every { smartDocumentsService.isEnabled() } returns true
        every {
            processDefinitionConverter.toRestProcessDefinition(zaaktypeBpmnConfiguration.processBinding!!, true)
        } returns restBpmnProcessDefinition
        every {
            restHumanTaskParametersConverter.convertHumanTaskParametersCollection(emptySet(), emptyList())
        } returns emptyList()
        every { zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(zaakType) } returns false

        `when`("converted to REST representation") {
            val restZaakafhandelParameters = restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(
                zaaktypeBpmnConfiguration,
                true
            )

            then("it leaves out whether the process definition may change, so that no Open Zaak call is made") {
                restZaakafhandelParameters.isProcessDefinitionChangeable shouldBe false
                verify(exactly = 0) { zaaktypeConfigurationBeheerService.isProcessDefinitionChangeable(any()) }
            }

            then("the created object is correct") {
                with(restZaakafhandelParameters) {
                    id shouldBe zaaktypeBpmnConfiguration.id
                    with(zaaktype) {
                        uuid shouldBe zaakType.url.extractUuid()
                        identificatie shouldBe zaakType.identificatie
                        doel shouldBe zaakType.doel
                        omschrijving shouldBe zaakType.omschrijving
                        hasServicenorm shouldBe false
                        versiedatum shouldBe zaakType.versiedatum
                        beginGeldigheid shouldBe zaakType.beginGeldigheid
                        eindeGeldigheid shouldBe zaakType.eindeGeldigheid
                        vertrouwelijkheidaanduiding?.name shouldBe zaakType.vertrouwelijkheidaanduiding?.name
                        isNuGeldig shouldBe true
                    }
                    defaultGroepId shouldBe null
                    creatiedatum shouldNotBe null
                    zaakNietOntvankelijkResultaattype shouldBe restResultType
                    productaanvraagtype shouldBe null
                    zaakbeeindigParameters shouldBe listOf(restZaakbeeindigParameter)
                    isZaakspecifiekAutoriseerbaar shouldBe false
                    smartDocuments shouldBe RestSmartDocuments(
                        isEnabledGlobally = true,
                        isEnabledForZaaktype = false
                    )
                    processDefinition shouldBe restBpmnProcessDefinition
                }
            }

            and("it has no settings of plan items, as its process definition has no plan items") {
                with(restZaakafhandelParameters) {
                    intakeMail shouldBe null
                    afrondenMail shouldBe null
                    humanTaskParameters shouldBe emptyList()
                    userEventListenerParameters shouldBe emptyList()
                }
            }
        }
    }

    given("a zaaktype that the zaakspecifieke autorisatie reports as zaakspecifiek autoriseerbaar") {
        val zaaktypeConfiguration = ZaaktypeConfiguration().apply { zaaktypeUuid = UUID.randomUUID() }
        val zaakType = createZaakType()
        every { smartDocumentsService.isEnabled() } returns true
        every { zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(zaakType) } returns true

        `when`("converted to REST representation") {
            val restZaaktypeConfiguration = restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(
                zaaktypeConfiguration,
                false,
                zaakType
            )

            then("the zaaktype configuration is marked as 'zaakspecifiek autoriseerbaar'") {
                restZaaktypeConfiguration.isZaakspecifiekAutoriseerbaar shouldBe true
            }
        }
    }

    given("a zaaktype CMMN configuration and the zaaktype it belongs to") {
        val zaaktypeCmmnConfiguration = createZaaktypeCmmnConfiguration()
        val zaakType = createZaakType()
        val resultaatType = createResultaatType()

        every {
            resultaattypeReferenceService.findNietOntvankelijkResultaattype(zaaktypeCmmnConfiguration)
        } returns resultaatType
        every {
            zaakbeeindigParameterConverter.convertZaakbeeindigParameters(zaaktypeCmmnConfiguration.getZaakbeeindigParameters())
        } returns emptyList()
        every { smartDocumentsService.isEnabled() } returns true
        every {
            processDefinitionConverter.toRestProcessDefinition(zaaktypeCmmnConfiguration.processBinding!!, true)
        } returns restCaseDefinition
        every {
            restHumanTaskParametersConverter.convertHumanTaskParametersCollection(any(), emptyList())
        } returns emptyList()
        every { zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(zaakType) } returns false

        `when`("converted to REST representation with the zaaktype passed in") {
            val restZaakafhandelParameters = restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(
                zaaktypeCmmnConfiguration,
                true,
                zaakType
            )

            then("the passed zaaktype is used and the zaaktype is not retrieved from the ZTC") {
                restZaakafhandelParameters.zaaktype.uuid shouldBe zaakType.url.extractUuid()
                verify(exactly = 0) { ztcClientService.readZaaktype(any<UUID>()) }
            }
        }
    }

    given("a zaaktype configuration that was never saved") {
        val zaaktypeConfiguration = ZaaktypeConfiguration().apply { zaaktypeUuid = UUID.randomUUID() }
        val zaakType = createZaakType()
        every { smartDocumentsService.isEnabled() } returns true
        every { zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(zaakType) } returns false

        `when`("converted to REST representation") {
            val restZaaktypeConfiguration = restZaaktypeConfigurationConverter.toRestZaaktypeConfiguration(
                zaaktypeConfiguration,
                false,
                zaakType
            )

            then("it names no process definition") {
                restZaaktypeConfiguration.processDefinition shouldBe null
            }
        }
    }

    context("Converting a zaaktype configuration to a row of the configuration list") {
        given("a zaaktype with a saved, valid CMMN configuration with a groep, SmartDocuments and BRP doelbindingen") {
            val zaaktype = createZaakType(
                identification = "fakeIdentificatie",
                omschrijving = "fakeOmschrijving",
                doel = "fakeDoel",
                beginGeldigheid = ZacTime.today().minusDays(1),
                eindeGeldigheid = ZacTime.today().plusDays(1)
            )
            val creatiedatum = ZacTime.now().minusDays(2)
            val zaaktypeCmmnConfiguration = createZaaktypeCmmnConfiguration(
                zaaktypeUUID = zaaktype.url.extractUuid(),
                creationDate = creatiedatum,
                groupId = "fakeGroepId",
                caseDefinitionId = "fakeCaseKey",
                smartDocumentsEnabled = true
            )
            every {
                processDefinitionConverter.toRestProcessDefinition(zaaktypeCmmnConfiguration.processBinding!!, false)
            } returns restCaseDefinition

            `when`("it is converted to a list row") {
                val restZaaktypeConfigurationOverzicht =
                    restZaaktypeConfigurationConverter.toRestZaaktypeConfigurationOverzicht(
                        zaaktypeConfiguration = zaaktypeCmmnConfiguration,
                        zaaktype = zaaktype
                    )

                then("the row has the zaaktype fields, the key and naam of its case definition, its creatiedatum and is valid") {
                    restZaaktypeConfigurationOverzicht shouldBe RestZaaktypeConfigurationOverzicht(
                        zaaktype = RestZaaktypeBeheerOverzicht(
                            uuid = zaaktype.url.extractUuid(),
                            identificatie = "fakeIdentificatie",
                            omschrijving = "fakeOmschrijving",
                            doel = "fakeDoel",
                            isNuGeldig = true,
                            beginGeldigheid = zaaktype.beginGeldigheid,
                            eindeGeldigheid = zaaktype.eindeGeldigheid
                        ),
                        processDefinition = RestProcessDefinitionOverzicht(key = "fakeCaseKey", naam = "fakeCaseName"),
                        creatiedatum = creatiedatum,
                        isValide = true
                    )
                }
                and("the zaaktype is not read again, and neither the zaakspecifieke autorisatie nor SmartDocuments is looked up") {
                    verify(exactly = 0) {
                        ztcClientService.readZaaktype(any<UUID>())
                        zaakspecifiekeAutorisatieService.isZaakspecifiekAutoriseerbaar(any())
                        smartDocumentsService.isEnabled()
                    }
                }
            }
        }

        given("a zaaktype with a saved BPMN configuration") {
            val zaaktype = createZaakType()
            val zaaktypeBpmnConfiguration = createZaaktypeBpmnConfiguration(
                zaaktypeUUID = zaaktype.url.extractUuid(),
                groupId = "fakeGroepId",
                bpmnProcessDefinitionKey = "fakeBpmnProcessDefinitionKey"
            )
            every {
                processDefinitionConverter.toRestProcessDefinition(zaaktypeBpmnConfiguration.processBinding!!, false)
            } returns createRestProcessDefinition(
                processEngine = ProcessEngine.BPMN,
                key = "fakeBpmnProcessDefinitionKey",
                naam = "fakeBpmnProcessDefinitionName"
            )

            `when`("it is converted to a list row") {
                val restZaaktypeConfigurationOverzicht =
                    restZaaktypeConfigurationConverter.toRestZaaktypeConfigurationOverzicht(
                        zaaktypeConfiguration = zaaktypeBpmnConfiguration,
                        zaaktype = zaaktype
                    )

                then("the row has the key and naam of the BPMN process definition and is valid") {
                    restZaaktypeConfigurationOverzicht.processDefinition shouldBe RestProcessDefinitionOverzicht(
                        key = "fakeBpmnProcessDefinitionKey",
                        naam = "fakeBpmnProcessDefinitionName"
                    )
                    restZaaktypeConfigurationOverzicht.isValide shouldBe true
                }
            }
        }

        given("a zaaktype without a saved configuration") {
            val zaaktype = createZaakType()
            val unsavedZaaktypeConfiguration = ZaaktypeConfiguration().apply {
                zaaktypeUuid = zaaktype.url.extractUuid()
            }

            `when`("it is converted to a list row") {
                val restZaaktypeConfigurationOverzicht =
                    restZaaktypeConfigurationConverter.toRestZaaktypeConfigurationOverzicht(
                        zaaktypeConfiguration = unsavedZaaktypeConfiguration,
                        zaaktype = zaaktype
                    )

                then("the row has no process definition and no creatiedatum, and is not valid") {
                    with(restZaaktypeConfigurationOverzicht) {
                        this.zaaktype.uuid shouldBe zaaktype.url.extractUuid()
                        processDefinition shouldBe null
                        creatiedatum shouldBe null
                        isValide shouldBe false
                    }
                }
                and("no process definition is read") {
                    verify(exactly = 0) { processDefinitionConverter.toRestProcessDefinition(any(), any()) }
                }
            }
        }

        given("a configuration without a process binding, which the health check reports as not valid") {
            val zaaktype = createZaakType()
            val zaaktypeConfiguration = ZaaktypeConfiguration().apply {
                zaaktypeUuid = zaaktype.url.extractUuid()
                groepID = "fakeGroepId"
                creatiedatum = ZacTime.now()
            }

            `when`("it is converted to a list row") {
                val restZaaktypeConfigurationOverzicht =
                    restZaaktypeConfigurationConverter.toRestZaaktypeConfigurationOverzicht(
                        zaaktypeConfiguration = zaaktypeConfiguration,
                        zaaktype = zaaktype
                    )

                then("the row is not valid, as the configuration is not valid for zaak creation") {
                    zaaktypeConfiguration.isValidForZaakCreation() shouldBe false
                    restZaaktypeConfigurationOverzicht.isValide shouldBe false
                }
            }
        }
    }
})
