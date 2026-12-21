/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldEqualJson
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import nl.info.zac.itest.client.DocumentHelper
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.TaskHelper
import nl.info.zac.itest.client.ZaakHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.COMMUNICATIEKANAAL_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_2024_01_01
import nl.info.zac.itest.config.ItestConfiguration.HUMAN_TASK_AANVULLENDE_INFORMATIE_NAAM
import nl.info.zac.itest.config.ItestConfiguration.INFORMATIE_OBJECT_TYPE_FACTUUR_UUID
import nl.info.zac.itest.config.ItestConfiguration.STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE
import nl.info.zac.itest.config.ItestConfiguration.TEST_KVK_NUMMER_1
import nl.info.zac.itest.config.ItestConfiguration.TEST_KVK_VESTIGINGSNUMMER_1
import nl.info.zac.itest.config.ItestConfiguration.TEST_PDF_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.TEST_PERSON_HENDRIKA_JANSE_BSN
import nl.info.zac.itest.config.ItestConfiguration.VERTROUWELIJKHEIDAANDUIDING_ZAAKVERTROUWELIJK
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_BETROKKENE_BELANGHEBBENDE
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_BETROKKENE_CONTACTPERSOON
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_BETROKKENE_MEDEAANVRAGER
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_IDENTIFICATIE
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrder
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrderAndExtraneousFields
import nl.info.zac.itest.util.todayInZac
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_OK

/**
 * This test creates multiple zaken, tasks and documents, indexes them, and performs searches.
 * It is limited in scope because previously run tests may already have created zaken, tasks and documents.
 * In the future, this test could be improved by first deleting all existing zaken, tasks and documents.
 */
@Suppress("LargeClass")
class SearchRestServiceTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val zaakHelper = ZaakHelper(zacClient)
    val taskHelper = TaskHelper(zacClient)
    val documentHelper = DocumentHelper(zacClient)
    val logger = KotlinLogging.logger {}
    val now = System.currentTimeMillis()

    context("Listing search results") {
        given(
            """
            A logged-in raadpleger and a zaak has been created and is indexed, 
            an 'aanvullende informatie' task has been added to the zaak and is indexed,
            and a document has been uploaded to the zaak and is indexed           
            """.trimIndent()
        ) {
            // First log in as a beheerder authorised in all domains
            // and create the zaken, tasks and documents and index them.
            // Make sure the zaak description and document title are unique for this test run,
            // because we use it later on to search on this zaak.
            val zaakDescription = "${SearchRestServiceTest::class.simpleName}-listingsearchresults-$now"
            val documentTitle = "${SearchRestServiceTest::class.simpleName}-listingsearchresults-$now"
            val documentAuthorName = "fakeAuthorNameForSearchRestServiceTest"
            val today = todayInZac()
            val aanvullendeInformatieTaskFatalDate = today.plusDays(1)
            val (zaakIdentification, zaakUuid) = zaakHelper.createZaak(
                zaakDescription = zaakDescription,
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                indexZaak = true,
                testUser = BEHEERDER_1
            )
            zaakHelper.addNatuurlijkPersoonBetrokkeneToZaak(
                zaakUuid = zaakUuid,
                roltypeUUID = ZAAKTYPE_CMMN_TEST_2_BETROKKENE_BELANGHEBBENDE,
                bsn = TEST_PERSON_HENDRIKA_JANSE_BSN,
                testUser = BEHEERDER_1
            )
            zaakHelper.addNietNatuurlijkPersoonBetrokkeneToZaak(
                zaakUuid = zaakUuid,
                roltypeUUID = ZAAKTYPE_CMMN_TEST_2_BETROKKENE_MEDEAANVRAGER,
                kvkNummer = TEST_KVK_NUMMER_1,
                testUser = BEHEERDER_1
            )
            zaakHelper.addNietNatuurlijkPersoonBetrokkeneToZaak(
                zaakUuid = zaakUuid,
                roltypeUUID = ZAAKTYPE_CMMN_TEST_2_BETROKKENE_CONTACTPERSOON,
                kvkNummer = TEST_KVK_NUMMER_1,
                vestigingsnummer = TEST_KVK_VESTIGINGSNUMMER_1,
                testUser = BEHEERDER_1
            )
            taskHelper.startAanvullendeInformatieTaskForZaak(
                zaakUuid = zaakUuid,
                zaakIdentificatie = zaakIdentification,
                fatalDate = aanvullendeInformatieTaskFatalDate,
                group = GROUP_BEHANDELAARS_TEST_1,
                waitForTaskToBeIndexed = true,
                testUser = BEHEERDER_1
            )
            documentHelper.uploadDocumentToZaak(
                zaakUuid = zaakUuid,
                documentTitle = documentTitle,
                authorName = documentAuthorName,
                fileName = TEST_PDF_FILE_NAME,
                indexDocument = true,
                testUser = BEHEERDER_1
            )

            `when`(
                """the search endpoint is called to search open zaken on the unique description
                    of the just created zaak"""
            ) {
                // keep on calling the search endpoint until we see the expected number of total objects
                // because the indexing will take some time to complete
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/list",
                    requestBodyAsString = """
                        {
                            "alleenMijnZaken": false,
                            "alleenOpenstaandeZaken": true,
                            "alleenAfgeslotenZaken": false,
                            "alleenMijnTaken": false,
                            "zoeken": { "ZAAK_OMSCHRIJVING": "$zaakDescription" },
                            "filters": {},
                            "datums": {},
                            "rows": 10,
                            "page": 0,
                            "type": "ZAAK"
                        }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1
                )

                then(
                    """
                        the response is successful and the search results contain the newly created zaak and includes
                        data about the started 'aanvullende informatie' task
                    """.trimMargin()
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrder """
                        {
                          "foutmelding" : "",
                          "resultaten" : [ {
                            "aantalOpenstaandeTaken" : 1,
                            "isAfgehandeld" : false,
                            "betrokkenen" : {
                              "Belanghebbende" : [ "P-${TEST_PERSON_HENDRIKA_JANSE_BSN}" ],
                              "Behandelaar" : [ "U-${GROUP_BEHANDELAARS_TEST_1.name}" ],
                              "Contactpersoon" : [ "V-${TEST_KVK_NUMMER_1}-${TEST_KVK_VESTIGINGSNUMMER_1}" ],
                              "Medeaanvrager" : [ "K-${TEST_KVK_NUMMER_1}" ]
                            },
                            "communicatiekanaal" : "$COMMUNICATIEKANAAL_TEST_1",
                            "groepId" : "${GROUP_BEHANDELAARS_TEST_1.name}",
                            "groepNaam" : "${GROUP_BEHANDELAARS_TEST_1.description}",
                            "id" : "$zaakUuid",
                            "identificatie" : "$zaakIdentification",
                            "isDeelzaak" : false,
                            "isHeropend" : false,
                            "isHoofdzaak" : false,
                            "isOpgeschort" : false,
                            "isVerlengd" : false,
                            "indicaties" : [ ],
                            "isZaakspecifiekGeautoriseerd" : false,
                            "omschrijving" : "$zaakDescription",
                            "rechten" : {
                              "canAfbreken" : false,
                              "canBehandelen" : false,
                              "canBekijkenZaakdata" : false,
                              "canBrondatumZetten" : false,
                              "canCreerenDocument" : false,
                              "canHeropenen" : false,
                              "canKoppelen" : false,
                              "canLezen" : true,
                              "canToekennen" : false,
                              "canToevoegenBagObject" : false,
                              "canToevoegenBetrokkeneBedrijf" : false,
                              "canToevoegenBetrokkenePersoon" : false,
                              "canToevoegenInitiatorBedrijf" : false,
                              "canToevoegenInitiatorPersoon" : false,
                              "canVersturenEmail" : false,
                              "canVersturenOntvangstbevestiging" : false,
                              "canVerwijderenBetrokkene" : false,
                              "canVerwijderenInitiator" : false,
                              "canWijzigen" : false,
                              "canWijzigenDoorlooptijd" : false,
                              "canWijzigenLocatie" : false
                            },
                            "registratiedatum" : "${todayInZac()}",
                            "startdatum" : "$DATE_2024_01_01",
                            "statusToelichting" : "Status gewijzigd",
                            "statustypeOmschrijving" : "$STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE",
                            "toelichting" : "null",
                            "type" : "ZAAK",
                            "uiterlijkeEinddatumAfdoening" : "$aanvullendeInformatieTaskFatalDate",
                            "vertrouwelijkheidaanduiding" : "OPENBAAR",
                            "zaaktypeOmschrijving" : "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION"
                          } ],
                          "totaal" : 1,
                          "filters" : {                            
                            "ZAAKTYPE" : [ 
                              {
                                "aantal" : 1,
                                "naam" : "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION"
                               } 
                            ],
                            "BEHANDELAAR": [ 
                              {
                                "aantal": 1,
                                "naam": "-NULL-"
                               } 
                             ],         
                            "GROEP" : [ 
                              {
                                "aantal" : 1,
                                "naam" : "${GROUP_BEHANDELAARS_TEST_1.description}"
                              } 
                            ],                           
                            "ZAAK_STATUS" : [ 
                              {
                                "aantal" : 1,
                                "naam" : "$STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE"
                              } 
                            ],
                            "ZAAK_RESULTAAT": [
                              {
                                "aantal": 1,
                                "naam": "-NULL-"
                              }
                            ],
                            "ZAAK_INDICATIES": [
                              {
                                "aantal": 1,
                                "naam": "-NULL-"
                              }
                            ],
                            "ZAAK_COMMUNICATIEKANAAL" : [ 
                              {
                                "aantal" : 1,
                                "naam" : "$COMMUNICATIEKANAAL_TEST_1"
                              } 
                            ],
                            "ZAAK_VERTROUWELIJKHEIDAANDUIDING" : [ 
                              {
                                "aantal" : 1,
                                "naam" : "OPENBAAR"
                              } 
                            ],
                            "ZAAK_ARCHIEF_NOMINATIE": [
                              {
                                "aantal": 1,
                                "naam": "-NULL-"
                              }
                            ]                         
                          }
                        }
                    """.trimIndent()
                }
            }

            `when`(
                """the search endpoint is called to search for 'aanvullende informatie' tasks"""
            ) {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/list",
                    requestBodyAsString = """
                       {
                        "alleenMijnZaken": false,
                        "alleenOpenstaandeZaken": false,
                        "alleenAfgeslotenZaken": false,
                        "alleenMijnTaken": false,
                        "zoeken": {},
                        "filters": { "TAAK_NAAM": { "values": [ "$HUMAN_TASK_AANVULLENDE_INFORMATIE_NAAM" ] } },
                        "datums": {},
                        "rows": 10,
                        "page": 0,
                        "type": "TAAK"
                        }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1,
                )
                then(
                    """
                    the response is successful and the search results include the filters corresponding to
                     the indexed tasks, and the returned permissions are those for the raadpleger role
                    """.trimMargin()
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    val aanvullendeInformatieTask = with(JSONObject(responseBody)) {
                        getInt("totaal") shouldBeGreaterThan 0
                        getJSONArray("resultaten")
                            .map { it as JSONObject }
                            .first { it.getString("zaakOmschrijving") == zaakDescription }
                    }
                    aanvullendeInformatieTask shouldNotBe null
                    aanvullendeInformatieTask.toString() shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        {
                            "creatiedatum": "$today",
                            "fataledatum": "$aanvullendeInformatieTaskFatalDate",
                            "groepNaam": "${GROUP_BEHANDELAARS_TEST_1.description}",
                            "naam": "$HUMAN_TASK_AANVULLENDE_INFORMATIE_NAAM",
                            "rechten": {
                                "canLezen": true,
                                "canToekennen": false,
                                "canToevoegenDocument": false,
                                "canWijzigen": false
                            },
                            "status": "NIET_TOEGEKEND",
                            "type": "TAAK",
                            "zaakIdentificatie": "$zaakIdentification",
                            "zaakOmschrijving": "$zaakDescription",
                            "zaakToelichting": "null",
                            "zaakUuid": "$zaakUuid",
                            "zaaktypeOmschrijving": "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION"
                        }
                    """.trimIndent()
                }
            }

            `when`(
                """the search endpoint is called to search for the uploaded document"""
            ) {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/list",
                    requestBodyAsString = """
                    {
                        "alleenMijnZaken": false,
                        "alleenOpenstaandeZaken": false,
                        "alleenAfgeslotenZaken": false,
                        "alleenMijnTaken": false,
                        "zoeken": { "DOCUMENT_TITEL": "$documentTitle" },
                        "filters": {},
                        "datums": {},
                        "rows": 10,
                        "page": 0,
                        "type": "DOCUMENT"
                    }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1,
                )
                then(
                    """
                    the response is successful and the search results should include the expected document
                    and the returned permissions are those for the raadpleger role
                    """.trimMargin()
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        {
                          "foutmelding" : "",
                          "resultaten" : [ {
                            "auteur" : "$documentAuthorName",
                            "bestandsnaam" : "$TEST_PDF_FILE_NAME",
                            "creatiedatum" : "$today",
                            "documentType" : "bijlage",
                            "formaat" : "application/pdf",
                            "hasGebruiksrecht" : false,
                            "isOndertekend" : false,
                            "isVergrendeld" : false,
                            "indicaties" : [ ],
                            "rechten" : {
                              "canConverteren": false,
                              "canLezen" : true,
                              "canOndertekenen" : false,
                              "canOntgrendelen" : false,
                              "canToevoegenNieuweVersie" : false,
                              "canVergrendelen" : false,
                              "canVerwijderen" : false,
                              "canWijzigen" : false
                            },
                            "registratiedatum" : "$today",
                            "status" : "in_bewerking",
                            "titel" : "$documentTitle",
                            "type" : "DOCUMENT",
                            "versie" : 1,
                            "vertrouwelijkheidaanduiding" : "$VERTROUWELIJKHEIDAANDUIDING_ZAAKVERTROUWELIJK",
                            "zaakIdentificatie" : "$zaakIdentification",
                            "zaakRelatie" : "Hoort bij, omgekeerd: kent",
                            "zaakUuid" : "$zaakUuid",
                            "zaaktypeIdentificatie" : "$ZAAKTYPE_CMMN_TEST_2_IDENTIFICATIE",
                            "zaaktypeOmschrijving" : "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION",
                            "zaaktypeUuid" : "$ZAAKTYPE_CMMN_TEST_2_UUID"
                          } ],
                          "totaal" : 1,
                          "filters" : {
                            "ZAAKTYPE" : [ {
                              "aantal" : 1,
                              "naam" : "Test zaaktype 2"
                            } ],
                            "DOCUMENT_STATUS" : [ {
                              "aantal" : 1,
                              "naam" : "in_bewerking"
                            } ],
                            "DOCUMENT_TYPE" : [ {
                              "aantal" : 1,
                              "naam" : "bijlage"
                            } ],
                            "DOCUMENT_VERGRENDELD_DOOR" : [ {
                              "aantal" : 1,
                              "naam" : "-NULL-"
                            } ],
                            "DOCUMENT_INDICATIES" : [ {
                              "aantal" : 1,
                              "naam" : "GEBRUIKSRECHT"
                            } ]
                          }
                        }
                    """.trimIndent()
                }
            }

            `when`(
                """the search endpoint is called to search for the tasks of the zaak
                    created from today through today in Europe/Amsterdam"""
            ) {
                val todayInAmsterdam = todayInZac()
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/list",
                    requestBodyAsString = """
                    {
                        "alleenMijnZaken": false,
                        "alleenOpenstaandeZaken": false,
                        "alleenAfgeslotenZaken": false,
                        "alleenMijnTaken": false,
                        "zoeken": { "TAAK_ZAAK_ID": "$zaakIdentification" },
                        "filters": {},
                        "datums": { "TAAK_CREATIEDATUM": { "from": "$todayInAmsterdam", "through": "$todayInAmsterdam" } },
                        "rows": 10,
                        "page": 0,
                        "type": "TAAK"
                    }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1,
                )
                then("the response is successful and the results include the task created today") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        {
                          "resultaten" : [ {
                            "naam" : "$HUMAN_TASK_AANVULLENDE_INFORMATIE_NAAM",
                            "zaakIdentificatie" : "$zaakIdentification"
                          } ],
                          "totaal" : 1
                        }
                    """.trimIndent()
                }
            }

            `when`(
                """the search endpoint is called to search for the uploaded document
                    registered from today through today in Europe/Amsterdam"""
            ) {
                val todayInAmsterdam = todayInZac()
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/list",
                    requestBodyAsString = """
                    {
                        "alleenMijnZaken": false,
                        "alleenOpenstaandeZaken": false,
                        "alleenAfgeslotenZaken": false,
                        "alleenMijnTaken": false,
                        "zoeken": { "DOCUMENT_TITEL": "$documentTitle" },
                        "filters": {},
                        "datums": {
                            "INFORMATIEOBJECT_REGISTRATIEDATUM": { "from": "$todayInAmsterdam", "through": "$todayInAmsterdam" }
                        },
                        "rows": 10,
                        "page": 0,
                        "type": "DOCUMENT"
                    }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1,
                )
                then("the response is successful and the results include the document registered today") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        {
                          "resultaten" : [ {
                            "titel" : "$documentTitle"
                          } ],
                          "totaal" : 1
                        }
                    """.trimIndent()
                }
            }

            `when`(
                """the search endpoint is called to search for the uploaded document
                    as a behandelaar authorised for the zaaktype of the (open) zaak the document belongs to"""
            ) {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/list",
                    requestBodyAsString = """
                    {
                        "alleenMijnZaken": false,
                        "alleenOpenstaandeZaken": false,
                        "alleenAfgeslotenZaken": false,
                        "alleenMijnTaken": false,
                        "zoeken": { "DOCUMENT_TITEL": "$documentTitle" },
                        "filters": {},
                        "datums": {},
                        "rows": 10,
                        "page": 0,
                        "type": "DOCUMENT"
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1,
                )
                then(
                    """
                    the response is successful and the returned document rights reflect that the zaak is open,
                    since the document is not definitief and not vergrendeld
                    """.trimMargin()
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        {
                          "resultaten" : [ {
                            "titel" : "$documentTitle",
                            "rechten" : {
                              "canConverteren": false,
                              "canLezen" : true,
                              "canOndertekenen" : true,
                              "canOntgrendelen" : false,
                              "canToevoegenNieuweVersie" : true,
                              "canVergrendelen" : true,
                              "canVerwijderen" : true,
                              "canWijzigen" : true
                            }
                          } ]
                        }
                    """.trimIndent()
                }
            }
        }
    }

    context("Searching free-text fields for part of a word") {
        given(
            """
            A zaak whose description holds a compound word and a word that Dutch stemming shortens, has been indexed,
            and a logged-in raadpleger
            """.trimIndent()
        ) {
            val zaakDescription = "Zoekregressietest bouwvergunning $now"
            val (zaakIdentification, _) = zaakHelper.createZaak(
                zaakDescription = zaakDescription,
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                indexZaak = true,
                testUser = BEHEERDER_1
            )

            fun searchZaken(zoekVeld: String, text: String) = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zoeken/list",
                requestBodyAsString = """
                    {
                        "alleenMijnZaken": false,
                        "alleenOpenstaandeZaken": true,
                        "alleenAfgeslotenZaken": false,
                        "alleenMijnTaken": false,
                        "zoeken": { "$zoekVeld": "$text" },
                        "filters": {},
                        "datums": {},
                        "rows": 10,
                        "page": 0,
                        "type": "ZAAK"
                    }
                """.trimIndent(),
                testUser = RAADPLEGER_1
            )

            val onlyTheZaak = """
                {
                  "resultaten" : [ {
                    "identificatie" : "$zaakIdentification",
                    "omschrijving" : "$zaakDescription"
                  } ],
                  "totaal" : 1
                }
            """.trimIndent()

            `when`("the zaak description is searched for a word that is part of a compound word in it") {
                val response = searchZaken("ZAAK_OMSCHRIJVING", "regressie $now")

                then("the zaak is found") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualJsonIgnoringOrderAndExtraneousFields onlyTheZaak
                }
            }

            `when`("the zaak description is searched for the end of a word that Dutch stemming shortens") {
                val response = searchZaken("ZAAK_OMSCHRIJVING", "vergunning $now")

                then("the zaak is found") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualJsonIgnoringOrderAndExtraneousFields onlyTheZaak
                }
            }

            `when`("all text is searched for a word that is part of a compound word in the zaak description") {
                val response = searchZaken("ALLE", "REGRESSIE $now")

                then("the zaak is found, whatever the case of the searched word") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualJsonIgnoringOrderAndExtraneousFields onlyTheZaak
                }
            }

            `when`("the zaak description is searched for its whole words and a stop word that it does not contain") {
                val response = searchZaken("ZAAK_OMSCHRIJVING", "de zoekregressietest $now")

                then("the zaak is found, because a search on whole words ignores the stop word") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualJsonIgnoringOrderAndExtraneousFields onlyTheZaak
                }
            }

            `when`("the zaak description is searched for a word that it does not contain") {
                val response = searchZaken("ZAAK_OMSCHRIJVING", "omgevingsvergunning $now")

                then("no zaak is found") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualJsonIgnoringOrderAndExtraneousFields """{ "totaal" : 0 }"""
                }
            }
        }
    }

    context("Listing zaken for information object type") {
        given(
            """Two zaken have been created, each with a different zaaktype, and have been indexed, 
                one of which can be linked to an information object of a specific type,
                and a logged-in raadpleger authorised for the domain of these zaaktypes"""
        ) {
            // make sure the zaak descriptions are unique for this test run,
            // because we use it later on to search on these zaken
            val zaak1Description = "${SearchRestServiceTest::class.simpleName}-listzakenforinformationobjecttype1-$now"
            val zaak2Description = "${SearchRestServiceTest::class.simpleName}-listzakenforinformationobjecttype2-$now"
            val (zaak1Identification, zaak1Uuid) = zaakHelper.createZaak(
                zaakDescription = zaak1Description,
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                indexZaak = true,
                testUser = BEHANDELAAR_1
            )
            val (zaak2Identification, zaak2Uuid) = zaakHelper.createZaak(
                zaakDescription = zaak2Description,
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_3_UUID,
                indexZaak = true,
                testUser = BEHANDELAAR_1
            )
            `when`(
                """
                the search endpoint is called to search for the first created zaak
                with a specific information object UUID
                """.trimMargin()
            ) {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/zaken",
                    requestBodyAsString = """
                        {
                            "rows": 5,
                            "page": 0,
                            "zaakIdentificator": "$zaak1Identification",
                            "informationObjectTypeUuids": ["$INFORMATIE_OBJECT_TYPE_FACTUUR_UUID"]
                        }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1
                )
                then(
                    """
                   the response is successful and the search results consists of the indexed zaak
                   with a 'linkable' flag set to true
                    """.trimMargin()
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                    {
                      "foutmelding" : "",
                      "resultaten" : [ 
                      {
                        "id" : "$zaak1Uuid",
                        "identificatie" : "$zaak1Identification",
                        "omschrijving" : "$zaak1Description",
                        "statustypeOmschrijving" : "Intake",
                        "toelichting" : "null",
                        "type" : "ZAAK",
                        "zaaktypeOmschrijving" : "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION"
                      } 
                      ],
                      "totaal" : 1,
                      "filters" : { }
                    }
                    """.trimIndent()
                }
            }

            `when`(
                """
                the search endpoint is called to search for the second created zaak
                with a specific information object UUID
                """.trimMargin()
            ) {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/zaken",
                    requestBodyAsString = """
                        {
                            "rows": 5,
                            "page": 0,
                            "zaakIdentificator": "$zaak2Identification",
                            "informationObjectTypeUuids": ["$INFORMATIE_OBJECT_TYPE_FACTUUR_UUID"]
                        }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1
                )
                then(
                    """
                      the response is successful and the search results consists of the indexed zaak
                      with a 'linkable' flag set to false
                    """.trimMargin()
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        {
                          "foutmelding" : "",
                          "resultaten" : [ 
                          {
                            "id" : "$zaak2Uuid",
                            "identificatie" : "$zaak2Identification",
                            "nietKoppelbaarReden" : "ZAAKTYPE_DOES_NOT_ALLOW_INFORMATIEOBJECTTYPE",
                            "omschrijving" : "$zaak2Description",
                            "statustypeOmschrijving" : "Intake",
                            "toelichting" : "null",
                            "type" : "ZAAK",
                            "zaaktypeOmschrijving" : "$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION"
                          } 
                          ],
                          "totaal" : 1,
                          "filters" : { }
                        }
                    """.trimIndent()
                }
            }

            `when`(
                """
                the search endpoint is called to search for the first created zaak 
                but with a non-existing information object UUID
                """.trimMargin()
            ) {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/zaken",
                    requestBodyAsString = """
                        {
                            "rows": 5,
                            "page": 0,
                            "zaakIdentificator": "$zaak1Identification",
                            "informationObjectTypeUuids": ["a47b0c7e-1d0d-4c33-918d-160677516f1c"]
                        }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1
                )
                then(
                    """
                    the response is successful and the search results consists of the indexed zaak
                    with a 'linkable' flag set to false
                    """
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        {
                            "foutmelding" : "",
                            "resultaten" : [
                            {
                                "id" : "$zaak1Uuid",
                                "identificatie" : "$zaak1Identification",
                                "nietKoppelbaarReden" : "ZAAKTYPE_DOES_NOT_ALLOW_INFORMATIEOBJECTTYPE",
                                "omschrijving" : "$zaak1Description",
                                "statustypeOmschrijving" : "Intake",
                                "toelichting" : "null",
                                "type" : "ZAAK",
                                "zaaktypeOmschrijving" : "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION"
                            }
                            ],
                            "totaal" : 1,
                            "filters" : { }
                        }
                    """.trimIndent()
                }
            }

            `when`(
                """
                the search endpoint is called with an explicit null value for the required non-blank zaakIdentificator parameter 
                """.trimMargin()
            ) {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/zaken",
                    requestBodyAsString = """
                        {
                            "rows": 5,
                            "page": 0,
                            "zaakIdentificator": null,
                            "informationObjectTypeUuids": ["a47b0c7e-1d0d-4c33-918d-160677516f1c"]
                        }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1
                )

                then(
                    """
                    the response is a HTTP bad request with the expected validation error message
                    """
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_BAD_REQUEST
                    responseBody shouldEqualJson """
                    {
                      "classViolations" : [ ],
                      "parameterViolations" : [ {
                        "constraintType" : "PARAMETER",
                        "message" : "must not be blank",
                        "path" : "listZakenForInformationObjectType.arg0.zaakIdentificator",
                        "value" : ""
                      } ],
                      "propertyViolations" : [ ],
                      "returnValueViolations" : [ ]
                    }
                    """.trimIndent()
                }
            }

            `when`(
                """
                the search endpoint is called without the required non-blank zaakIdentificator parameter 
                """.trimMargin()
            ) {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/zaken",
                    requestBodyAsString = """
                        {
                            "rows": 5,
                            "page": 0,
                            "informationObjectTypeUuids": ["a47b0c7e-1d0d-4c33-918d-160677516f1c"]
                        }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1
                )

                then(
                    """
                    the response is a HTTP bad request with the expected validation error message
                    """
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_BAD_REQUEST
                    responseBody shouldEqualJson """
                    {
                      "classViolations" : [ ],
                      "parameterViolations" : [ {
                        "constraintType" : "PARAMETER",
                        "message" : "must not be blank",
                        "path" : "listZakenForInformationObjectType.arg0.zaakIdentificator",
                        "value" : ""
                      } ],
                      "propertyViolations" : [ ],
                      "returnValueViolations" : [ ]
                    }
                    """.trimIndent()
                }
            }

            `when`(
                """
                the search endpoint is called with a blank value for the non-blank zaakIdentificator parameter 
                """.trimMargin()
            ) {
                val zaakIdentificatorValue = "   "
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zoeken/zaken",
                    requestBodyAsString = """
                        {
                            "rows": 5,
                            "page": 0,
                            "zaakIdentificator": "$zaakIdentificatorValue",
                            "informationObjectTypeUuids": ["a47b0c7e-1d0d-4c33-918d-160677516f1c"]
                        }
                    """.trimIndent(),
                    testUser = RAADPLEGER_1
                )

                then(
                    """
                    the response is a HTTP bad request with the expected validation error message
                    """
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_BAD_REQUEST
                    responseBody shouldEqualJson """
                    {
                      "classViolations" : [ ],
                      "parameterViolations" : [ {
                        "constraintType" : "PARAMETER",
                        "message" : "must not be blank",
                        "path" : "listZakenForInformationObjectType.arg0.zaakIdentificator",
                        "value" : "$zaakIdentificatorValue"
                      } ],
                      "propertyViolations" : [ ],
                      "returnValueViolations" : [ ]
                    }
                    """.trimIndent()
                }
            }
        }
    }
})
