/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldContainJsonKeyValue
import io.kotest.assertions.json.shouldEqualJson
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.BPMN_TEST_PROCESS_DEFINITION_KEY
import nl.info.zac.itest.config.ItestConfiguration.BPMN_TEST_PROCESS_DEFINITION_NAME
import nl.info.zac.itest.config.ItestConfiguration.PRODUCTAANVRAAG_TYPE_2
import nl.info.zac.itest.config.ItestConfiguration.PRODUCTAANVRAAG_TYPE_3
import nl.info.zac.itest.config.ItestConfiguration.VERTROUWELIJKHEIDAANDUIDING_OPENBAAR
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_IDENTIFICATIE
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_IDENTIFICATIE
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_RESULTAATTYPE_GEWEIGERD_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_IDENTIFICATIE
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_BEEINDIG_VERZOEK_IS_BIJ_VERKEERDE_ORGANISATIE_INGEDIEND_ID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_BEEINDIG_VERZOEK_IS_BIJ_VERKEERDE_ORGANISATIE_INGEDIEND_NAME
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_BEEINDIG_VERZOEK_IS_DOOR_INITIATOR_INGETROKKEN_ID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_BEEINDIG_VERZOEK_IS_DOOR_INITIATOR_INGETROKKEN_NAME
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_BEEINDIG_ZAAK_IS_EEN_DUPLICAAT_ID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_BEEINDIG_ZAAK_IS_EEN_DUPLICAAT_NAME
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrder
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrderAndExtraneousFields
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_OK
import java.util.UUID

class ZaaktypeConfigurationRestServiceTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)

    fun readZaaktypeCmmnTest1Configuration() = JSONObject(
        itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/zaakafhandelparameters/$ZAAKTYPE_CMMN_TEST_1_UUID",
            testUser = BEHEERDER_1
        ).bodyAsString
    )

    fun JSONObject.defaultZaakafzenderMail() = getJSONArray("zaakAfzenders")
        .map { it as JSONObject }
        .single { it.getBoolean("isDefaultMail") }
        .getString("mail")

    given("Zaaktype CMMN configurations have been created for the CMMN test zaaktypes, and a beheerder is logged in") {
        `when`("the beheerder lists one page with all zaaktype configurations") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters?page=0&rows=1000",
                testUser = BEHEERDER_1
            )
            val responseBody = response.bodyAsString
            logger.info { "Response: $responseBody" }
            val restZaaktypeConfigurationOverzichten = JSONObject(responseBody).getJSONArray("resultaten")
                .map { it as JSONObject }

            then("the response is ok") {
                response.code shouldBe HTTP_OK
            }
            and("each list item has only the fields that the Zaakafhandelparameters page shows") {
                restZaaktypeConfigurationOverzichten.forEach { restZaaktypeConfigurationOverzicht ->
                    (restZaaktypeConfigurationOverzicht.keySet() - setOf("processDefinition", "creatiedatum"))
                        .shouldContainExactlyInAnyOrder("zaaktype", "isValide")
                    restZaaktypeConfigurationOverzicht.getJSONObject("zaaktype").keySet() - setOf(
                        "uuid",
                        "identificatie",
                        "omschrijving",
                        "doel",
                        "isNuGeldig",
                        "beginGeldigheid",
                        "eindeGeldigheid"
                    ) shouldBe emptySet()
                    restZaaktypeConfigurationOverzicht.optJSONObject("processDefinition")?.keySet()
                        ?.shouldContainExactlyInAnyOrder("key", "naam")
                }
            }
            and(
                "the item of the '$ZAAKTYPE_CMMN_TEST_1_DESCRIPTION' zaaktype has its zaaktype, its case definition " +
                    "and its creatiedatum, and is valid"
            ) {
                val restZaaktypeConfigurationOverzicht = restZaaktypeConfigurationOverzichten.single {
                    it.getJSONObject("zaaktype").getString("uuid") == ZAAKTYPE_CMMN_TEST_1_UUID.toString()
                }
                with(restZaaktypeConfigurationOverzicht.toString()) {
                    shouldContainJsonKeyValue("zaaktype.identificatie", ZAAKTYPE_CMMN_TEST_1_IDENTIFICATIE)
                    shouldContainJsonKeyValue("zaaktype.omschrijving", ZAAKTYPE_CMMN_TEST_1_DESCRIPTION)
                    shouldContainJsonKeyValue("zaaktype.isNuGeldig", true)
                    shouldContainJsonKeyValue("processDefinition.key", "generiek-zaakafhandelmodel")
                    shouldContainJsonKeyValue("processDefinition.naam", "Generiek zaakafhandelmodel")
                    shouldContainJsonKeyValue("isValide", true)
                }
                restZaaktypeConfigurationOverzicht.has("creatiedatum") shouldBe true
            }
            and("an item without a process definition has no creatiedatum and is not valid") {
                restZaaktypeConfigurationOverzichten.filterNot { it.has("processDefinition") }.forEach {
                    it.has("creatiedatum") shouldBe false
                    it.getBoolean("isValide") shouldBe false
                }
            }
        }
    }

    given(
        """
        Zaaktype CMMN configurations have been created for the CMMN test zaaktypes,
        a test domein exists in the domein reference table, 
        and a beheerder is logged in
        """.trimIndent()
    ) {
        `when`(
            "the list zaaktype configurations endpoint is called for the '$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION' zaaktype"
        ) {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/$ZAAKTYPE_CMMN_TEST_3_UUID",
                testUser = BEHEERDER_1
            )
            then("the response should be ok and it should return the zaaktype configurations") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                with(responseBody) {
                    shouldContainJsonKeyValue(
                        "zaaktype.identificatie",
                        ZAAKTYPE_CMMN_TEST_3_IDENTIFICATIE
                    )
                    shouldContainJsonKeyValue("isZaakspecifiekAutoriseerbaar", false)
                }
            }
        }
        `when`(
            "the list zaaktype configurations endpoint is called for the '$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION' zaaktype"
        ) {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/$ZAAKTYPE_CMMN_TEST_2_UUID",
                testUser = BEHEERDER_1
            )
            then(
                "the response should be ok and it should return the zaaktype configurations"
            ) {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                    {
                      "betrokkeneKoppelingen": {
                        "isBrpKoppelenEnabled": true,
                        "isKvkKoppelenEnabled": true
                      },
                      "brpDoelbindingen": {
                        "raadpleegWaarde": "BRPACT-AlgemeneTaken",
                        "verwerkingregisterWaarde": "Algemeen",
                        "zoekWaarde": "BRPACT-ZoekenAlgemeen"
                      },
                      "defaultGroepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                      "mailtemplateKoppelingen": [
                        {
                          "mailtemplate": {
                            "body": "<p>Beste {ZAAK_INITIATOR},</p><p></p><p>Uw verzoek over {ZAAKTYPE_OMSCHRIJVING} met zaaknummer {ZAAK_NUMMER} wordt niet in behandeling genomen. Voor meer informatie gaat u naar Mijn Loket.</p><p></p><p>Met vriendelijke groet,</p><p></p><p>Gemeente Dommeldam</p>",
                            "defaultMailtemplate": true,
                            "id": 2,
                            "mail": "ZAAK_NIET_ONTVANKELIJK",
                            "mailTemplateNaam": "Zaak niet ontvankelijk",
                            "onderwerp": "<p>Wij hebben uw verzoek niet in behandeling genomen (zaaknummer: {ZAAK_NUMMER})</p>",
                            "variabelen": [
                              "GEMEENTE",
                              "ZAAK_NUMMER",
                              "ZAAKTYPE_OMSCHRIJVING",
                              "ZAAKTYPE_OMSCHRIJVING_GENERIEK",
                              "ZAAK_STATUS",
                              "ZAAK_REGISTRATIEDATUM",
                              "ZAAK_STARTDATUM",
                              "ZAAK_STREEFDATUM",
                              "ZAAK_FATALEDATUM",
                              "ZAAK_OMSCHRIJVING",
                              "ZAAK_TOELICHTING",
                              "ZAAK_INITIATOR",
                              "ZAAK_INITIATOR_ADRES"
                            ]
                          }
                        }
                      ],
                      "productaanvraagtype": "$PRODUCTAANVRAAG_TYPE_2",
                      "smartDocuments": {
                        "isEnabledForZaaktype": true,
                        "isEnabledGlobally": true
                      },
                      "uiterlijkeEinddatumAfdoeningWaarschuwing": 1,
                      "isValide": true,
                      "zaakAfzenders": [
                        {
                          "isDefaultMail": true,
                          "mail": "GEMEENTE",
                          "replyTo": "GEMEENTE",
                          "isSpeciaal": true
                        },
                        {
                          "isDefaultMail": false,
                          "mail": "MEDEWERKER",
                          "isSpeciaal": true
                        }
                      ],
                      "zaakNietOntvankelijkResultaattype": {
                        "archiefNominatie": "VERNIETIGEN",
                        "archiefTermijn": "1 jaar",
                        "isBesluitVerplicht": false,
                        "bronArchiefprocedure": {
                          "afleidingswijze": "afgehandeld",
                          "datumkenmerk": "",
                          "einddatumBekend": false,
                          "objecttype": "",
                          "registratie": ""
                        },
                        "isDatumKenmerkVerplicht": false,
                        "id": "$ZAAKTYPE_CMMN_TEST_2_RESULTAATTYPE_GEWEIGERD_UUID",
                        "naam": "Geweigerd",
                        "naamGeneriek": "Geweigerd",
                        "toelichting": "Het afhandelen van een geschil dat door een derde aanhangig wordt gemaakt omdat deze een (vermeend) nadeel heeft ondervonden door het (niet) handelen van de instelling",
                        "isVervaldatumBesluitVerplicht": false
                      },
                      "zaakbeeindigParameters": [],
                      "isZaakspecifiekAutoriseerbaar": true,
                      "zaaktype": {
                        "beginGeldigheid": "2023-10-01",
                        "doel": "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION",
                        "identificatie": "$ZAAKTYPE_CMMN_TEST_2_IDENTIFICATIE",
                        "isNuGeldig": true,
                        "omschrijving": "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION",
                        "hasServicenorm": false,
                        "uuid": "$ZAAKTYPE_CMMN_TEST_2_UUID",
                        "versiedatum": "2023-10-01",
                        "vertrouwelijkheidaanduiding": "$VERTROUWELIJKHEIDAANDUIDING_OPENBAAR"
                      },
                      "processDefinition": {
                        "processEngine": "CMMN",
                        "humanTaskDefinitions": [
                          {
                            "defaultFormulierDefinitie": "AANVULLENDE_INFORMATIE",
                            "id": "AANVULLENDE_INFORMATIE",
                            "naam": "Aanvullende informatie",
                            "type": "HUMAN_TASK"
                          },
                          {
                            "defaultFormulierDefinitie": "GOEDKEUREN",
                            "id": "GOEDKEUREN",
                            "naam": "Goedkeuren",
                            "type": "HUMAN_TASK"
                          },
                          {
                            "defaultFormulierDefinitie": "EXTERN_ADVIES_VASTLEGGEN",
                            "id": "ADVIES_EXTERN",
                            "naam": "Advies extern",
                            "type": "HUMAN_TASK"
                          },
                          {
                            "defaultFormulierDefinitie": "DOCUMENT_VERZENDEN_POST",
                            "id": "DOCUMENT_VERZENDEN_POST",
                            "naam": "Document verzenden",
                            "type": "HUMAN_TASK"
                          },
                          {
                            "defaultFormulierDefinitie": "ADVIES",
                            "id": "ADVIES_INTERN",
                            "naam": "Advies intern",
                            "type": "HUMAN_TASK"
                          }
                        ],
                        "key": "generiek-zaakafhandelmodel",
                        "naam": "Generiek zaakafhandelmodel",
                        "userEventListenerDefinitions": [
                          {
                            "defaultFormulierDefinitie": "DEFAULT_TAAKFORMULIER",
                            "id": "INTAKE_AFRONDEN",
                            "naam": "Intake afronden",
                            "type": "USER_EVENT_LISTENER"
                          },
                          {
                            "defaultFormulierDefinitie": "DEFAULT_TAAKFORMULIER",
                            "id": "ZAAK_AFHANDELEN",
                            "naam": "Zaak afhandelen",
                            "type": "USER_EVENT_LISTENER"
                          }
                        ]
                      },
                      "intakeMail": "BESCHIKBAAR_UIT",
                      "afrondenMail": "BESCHIKBAAR_UIT",
                      "humanTaskParameters": [
                        {
                          "actief": true,
                          "formulierDefinitieId": "AANVULLENDE_INFORMATIE",
                          "planItemDefinition": {
                            "defaultFormulierDefinitie": "AANVULLENDE_INFORMATIE",
                            "id": "AANVULLENDE_INFORMATIE",
                            "naam": "Aanvullende informatie",
                            "type": "HUMAN_TASK"
                          },
                          "referentieTabellen": []
                        },
                        {
                          "actief": true,
                          "formulierDefinitieId": "GOEDKEUREN",
                          "planItemDefinition": {
                            "defaultFormulierDefinitie": "GOEDKEUREN",
                            "id": "GOEDKEUREN",
                            "naam": "Goedkeuren",
                            "type": "HUMAN_TASK"
                          },
                          "referentieTabellen": []
                        },
                        {
                          "actief": true,
                          "formulierDefinitieId": "EXTERN_ADVIES_VASTLEGGEN",
                          "planItemDefinition": {
                            "defaultFormulierDefinitie": "EXTERN_ADVIES_VASTLEGGEN",
                            "id": "ADVIES_EXTERN",
                            "naam": "Advies extern",
                            "type": "HUMAN_TASK"
                          },
                          "referentieTabellen": []
                        },
                        {
                          "actief": true,
                          "formulierDefinitieId": "DOCUMENT_VERZENDEN_POST",
                          "planItemDefinition": {
                            "defaultFormulierDefinitie": "DOCUMENT_VERZENDEN_POST",
                            "id": "DOCUMENT_VERZENDEN_POST",
                            "naam": "Document verzenden",
                            "type": "HUMAN_TASK"
                          },
                          "referentieTabellen": []
                        },
                        {
                          "actief": true,
                          "formulierDefinitieId": "ADVIES",
                          "planItemDefinition": {
                            "defaultFormulierDefinitie": "ADVIES",
                            "id": "ADVIES_INTERN",
                            "naam": "Advies intern",
                            "type": "HUMAN_TASK"
                          },
                          "referentieTabellen": [
                            {
                              "tabel": {
                                "valuesCount": 5,
                                "code": "ADVIES",
                                "id": 1,
                                "name": "Advies",
                                "systemTable": true,
                                "values": []
                              },
                              "veld": "ADVIES"
                            }
                          ]
                        }
                      ],
                      "userEventListenerParameters": [
                        {
                          "id": "INTAKE_AFRONDEN",
                          "naam": "Intake afronden"
                        },
                        {
                          "id": "ZAAK_AFHANDELEN",
                          "naam": "Zaak afhandelen"
                        }
                      ],
                      "automaticEmailConfirmation": {
                        "emailReply": "reply@example.com",
                        "emailSender": "GEMEENTE",
                        "isEnabled": true,
                        "templateName": "Ontvangstbevestiging"
                      }
                    }
                """.trimIndent()
            }
        }
        `when`("the list process definitions endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/process-definitions",
                testUser = BEHEERDER_1
            )
            val processDefinitions = JSONArray(response.bodyAsString).let { array ->
                (0 until array.length()).map(array::getJSONObject)
            }
            then("the response should be ok and it should return all available CMMN case definitions with their plan items") {
                logger.info { "Response: ${response.bodyAsString}" }
                response.code shouldBe HTTP_OK
                JSONArray(processDefinitions.filter { it.getString("processEngine") == "CMMN" }).toString() shouldEqualJsonIgnoringOrder """
                    [ {
                      "processEngine" : "CMMN",
                      "humanTaskDefinitions" : [ {
                        "defaultFormulierDefinitie" : "AANVULLENDE_INFORMATIE",
                        "id" : "AANVULLENDE_INFORMATIE",
                        "naam" : "Aanvullende informatie",
                        "type" : "HUMAN_TASK"
                      }, {
                        "defaultFormulierDefinitie" : "GOEDKEUREN",
                        "id" : "GOEDKEUREN",
                        "naam" : "Goedkeuren",
                        "type" : "HUMAN_TASK"
                      }, {
                        "defaultFormulierDefinitie" : "ADVIES",
                        "id" : "ADVIES_INTERN",
                        "naam" : "Advies intern",
                        "type" : "HUMAN_TASK"
                      }, {
                        "defaultFormulierDefinitie" : "EXTERN_ADVIES_VASTLEGGEN",
                        "id" : "ADVIES_EXTERN",
                        "naam" : "Advies extern",
                        "type" : "HUMAN_TASK"
                      }, {
                        "defaultFormulierDefinitie" : "DOCUMENT_VERZENDEN_POST",
                        "id" : "DOCUMENT_VERZENDEN_POST",
                        "naam" : "Document verzenden",
                        "type" : "HUMAN_TASK"
                      } ],
                      "key" : "generiek-zaakafhandelmodel",
                      "naam" : "Generiek zaakafhandelmodel",
                      "userEventListenerDefinitions" : [ {
                        "defaultFormulierDefinitie" : "DEFAULT_TAAKFORMULIER",
                        "id" : "INTAKE_AFRONDEN",
                        "naam" : "Intake afronden",
                        "type" : "USER_EVENT_LISTENER"
                      }, {
                        "defaultFormulierDefinitie" : "DEFAULT_TAAKFORMULIER",
                        "id" : "ZAAK_AFHANDELEN",
                        "naam" : "Zaak afhandelen",
                        "type" : "USER_EVENT_LISTENER"
                      } ]
                    } ]
                """.trimIndent()
            }
            and("it also returns the BPMN process definitions, which have no plan items") {
                processDefinitions.single { it.getString("key") == BPMN_TEST_PROCESS_DEFINITION_KEY }.toString() shouldEqualJson """
                    {
                      "processEngine": "BPMN",
                      "key": "$BPMN_TEST_PROCESS_DEFINITION_KEY",
                      "naam": "$BPMN_TEST_PROCESS_DEFINITION_NAME",
                      "humanTaskDefinitions": [],
                      "userEventListenerDefinitions": []
                    }
                """.trimIndent()
            }
        }
        `when`("the list zaakbeeindigredenen endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/zaakbeeindigredenen",
                testUser = BEHEERDER_1
            )
            then("the response should be ok and it should return all available zaakbeeindigredenen") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringOrder """
                    [ 
                        {
                          "id" : "$ZAAK_BEEINDIG_VERZOEK_IS_DOOR_INITIATOR_INGETROKKEN_ID",
                          "naam" : "$ZAAK_BEEINDIG_VERZOEK_IS_DOOR_INITIATOR_INGETROKKEN_NAME"
                        },
                        {
                          "id" : "$ZAAK_BEEINDIG_ZAAK_IS_EEN_DUPLICAAT_ID",
                          "naam" : "$ZAAK_BEEINDIG_ZAAK_IS_EEN_DUPLICAAT_NAME"
                        }, 
                        {
                          "id" : "$ZAAK_BEEINDIG_VERZOEK_IS_BIJ_VERKEERDE_ORGANISATIE_INGEDIEND_ID",
                          "naam" : "$ZAAK_BEEINDIG_VERZOEK_IS_BIJ_VERKEERDE_ORGANISATIE_INGEDIEND_NAME"
                        }
                    ]
                """.trimIndent()
            }
        }
        `when`("the list formulier definities endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/formulierdefinities",
                testUser = BEHEERDER_1
            )
            then("the response should be ok and it should return all available formulierdefinities") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJson """
                    [ {
                      "id" : "DEFAULT_TAAKFORMULIER",
                      "veldDefinities" : [ ]
                    }, {
                      "id" : "AANVULLENDE_INFORMATIE",
                      "veldDefinities" : [ ]
                    }, {
                      "id" : "ADVIES",
                      "veldDefinities" : [ {
                        "naam" : "ADVIES",
                        "waarde" : "ADVIES"
                      } ]
                    }, {
                      "id" : "EXTERN_ADVIES_VASTLEGGEN",
                      "veldDefinities" : [ ]
                    }, {
                      "id" : "EXTERN_ADVIES_MAIL",
                      "veldDefinities" : [ ]
                    }, {
                      "id" : "GOEDKEUREN",
                      "veldDefinities" : [ ]
                    }, {
                      "id" : "DOCUMENT_VERZENDEN_POST",
                      "veldDefinities" : [ ]
                    } ]
                """.trimIndent()
            }
        }
    }

    given("A CMMN zaaktype with a stored configuration with a default groep and a default zaakafzender") {
        `when`("a beheerder stores a configuration for it without a default groep") {
            val response = zacClient.createZaaktypeCmmnConfiguration(
                zaakTypeIdentificatie = ZAAKTYPE_CMMN_TEST_1_IDENTIFICATIE,
                zaakTypeUuid = ZAAKTYPE_CMMN_TEST_1_UUID,
                zaakTypeDescription = ZAAKTYPE_CMMN_TEST_1_DESCRIPTION,
                productaanvraagType = PRODUCTAANVRAAG_TYPE_3,
                defaultGroepId = null,
                testUser = BEHEERDER_1
            )

            then(
                "the request fails with a validation error on the default groep and the stored configuration keeps its default groep"
            ) {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody shouldEqualJson """
                    {
                      "classViolations": [],
                      "parameterViolations": [
                        {
                          "constraintType": "PARAMETER",
                          "message": "must not be blank",
                          "path": "createOrUpdateZaaktypeConfiguration.arg1.defaultGroepId",
                          "value": ""
                        }
                      ],
                      "propertyViolations": [],
                      "returnValueViolations": []
                    }
                """.trimIndent()
                readZaaktypeCmmnTest1Configuration().getString("defaultGroepId") shouldBe
                    GROUP_BEHANDELAARS_TEST_1.name
            }
        }

        `when`("a beheerder stores a configuration for it with a default zaakafzender with a blank e-mail address") {
            val response = zacClient.createZaaktypeCmmnConfiguration(
                zaakTypeIdentificatie = ZAAKTYPE_CMMN_TEST_1_IDENTIFICATIE,
                zaakTypeUuid = ZAAKTYPE_CMMN_TEST_1_UUID,
                zaakTypeDescription = ZAAKTYPE_CMMN_TEST_1_DESCRIPTION,
                productaanvraagType = PRODUCTAANVRAAG_TYPE_3,
                defaultZaakafzenderMail = " ",
                testUser = BEHEERDER_1
            )

            then(
                """
                the request fails with a validation error on the zaakafzender e-mail address
                and the stored configuration keeps its default zaakafzender
                """
            ) {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody shouldEqualJson """
                    {
                      "classViolations": [],
                      "parameterViolations": [],
                      "propertyViolations": [
                        {
                          "constraintType": "PROPERTY",
                          "message": "must not be blank",
                          "path": "mail",
                          "value": " "
                        }
                      ],
                      "returnValueViolations": []
                    }
                """.trimIndent()
                readZaaktypeCmmnTest1Configuration().defaultZaakafzenderMail() shouldBe "GEMEENTE"
            }
        }
    }

    given("A CMMN zaaktype with a stored configuration bound to a deployed CMMN case definition") {
        `when`("a beheerder stores a configuration for it with a CMMN case definition key that is not deployed") {
            val storedConfiguration = readZaaktypeCmmnTest1Configuration()

            val response = zacClient.createZaaktypeCmmnConfiguration(
                zaakTypeIdentificatie = ZAAKTYPE_CMMN_TEST_1_IDENTIFICATIE,
                zaakTypeUuid = ZAAKTYPE_CMMN_TEST_1_UUID,
                zaakTypeDescription = ZAAKTYPE_CMMN_TEST_1_DESCRIPTION,
                productaanvraagType = PRODUCTAANVRAAG_TYPE_3,
                caseDefinitionKey = "fakeUndeployedCaseDefinition",
                testUser = BEHEERDER_1
            )

            then(
                "the request fails with the error code that tells the CMMN case definition cannot be found, " +
                    "and the stored configuration is unchanged"
            ) {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody shouldEqualJson """{ "message": "msg.error.cmmn.case.definition.not.found" }"""
                readZaaktypeCmmnTest1Configuration().toString() shouldEqualJsonIgnoringOrder
                    storedConfiguration.toString()
            }
        }

        `when`("a beheerder stores a configuration for it with a BPMN process definition key that holds a NUL character") {
            val storedConfiguration = readZaaktypeCmmnTest1Configuration()

            val response = zacClient.createZaaktypeBpmnConfiguration(
                zaakTypeUuid = ZAAKTYPE_CMMN_TEST_1_UUID,
                zaakTypeDescription = ZAAKTYPE_CMMN_TEST_1_DESCRIPTION,
                bpmnProcessDefinitionKey = "${BPMN_TEST_PROCESS_DEFINITION_KEY}\\u0000",
                productaanvraagType = PRODUCTAANVRAAG_TYPE_3,
                defaultGroupName = GROUP_BEHANDELAARS_TEST_1.name,
                defaultBehandelaarId = BEHANDELAAR_1.username,
                nietOntvankelijkResultaattype = UUID.fromString(ZAAKTYPE_CMMN_TEST_2_RESULTAATTYPE_GEWEIGERD_UUID),
                testUser = BEHEERDER_1
            )

            then(
                "the request fails with the generic validation error code, without any SQL text, " +
                    "and the stored configuration is unchanged"
            ) {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody shouldEqualJson """{ "message": "msg.error.validation.generic" }"""
                readZaaktypeCmmnTest1Configuration().toString() shouldEqualJsonIgnoringOrder
                    storedConfiguration.toString()
            }
        }
    }
})
