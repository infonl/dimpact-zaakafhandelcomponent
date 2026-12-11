/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldContainJsonKey
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.GROUP_RAADPLEGERS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.BAG_MOCK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.BAG_TEST_ADRES_1_IDENTIFICATION
import nl.info.zac.itest.config.ItestConfiguration.COMMUNICATIEKANAAL_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.COMMUNICATIEKANAAL_TEST_2
import nl.info.zac.itest.config.ItestConfiguration.DATE_2024_01_01
import nl.info.zac.itest.config.ItestConfiguration.DATE_2024_01_31
import nl.info.zac.itest.config.ItestConfiguration.DATE_2025_01_01
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2024_01_01
import nl.info.zac.itest.config.ItestConfiguration.PDF_MEDIA_TYPE
import nl.info.zac.itest.config.ItestConfiguration.TEST_PDF_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.VERTROUWELIJKHEIDAANDUIDING_OPENBAAR
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_4_RESULTAATTYPE_AFGEBROKEN_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_4_SERVICENORM_DAYS
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_4_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_DESCRIPTION_1
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.util.shouldEqualJsonIgnoringExtraneousFields
import nl.info.zac.itest.util.sleepForOpenZaakUniqueConstraint
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.format.DateTimeFormatter
import java.util.UUID

private val HISTORY_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy")

class ZaakRestServiceHistoryTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient()

    given("A zaak exists and another zaak is linked to it as a gerelateerde zaak") {
        lateinit var zaakUuid: UUID
        lateinit var gerelateerdeZaakIdentificatie: String
        lateinit var gerelateerdeZaakUuid: UUID

        zacClient.createZaakAndRetrieve(
            description = ZAAK_DESCRIPTION_1,
            groupId = GROUP_RAADPLEGERS_TEST_1.name,
            groupName = GROUP_RAADPLEGERS_TEST_1.description,
            startDate = DATE_TIME_2024_01_01,
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        ).run {
            JSONObject(bodyAsString).run {
                zaakUuid = getString("uuid").run(UUID::fromString)
            }
        }
        zacClient.createZaakAndRetrieve(
            description = ZAAK_DESCRIPTION_1,
            groupId = GROUP_RAADPLEGERS_TEST_1.name,
            groupName = GROUP_RAADPLEGERS_TEST_1.description,
            startDate = DATE_TIME_2024_01_01,
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        ).run {
            JSONObject(bodyAsString).run {
                gerelateerdeZaakUuid = getString("uuid").run(UUID::fromString)
                gerelateerdeZaakIdentificatie = getString("identificatie")
            }
        }
        itestHttpClient.performPatchRequest(
            url = "$ZAC_API_URI/zaken/zaak/koppel",
            requestBodyAsString = """
                {
                    "zaakUuid": "$zaakUuid",
                    "teKoppelenZaakUuid": "$gerelateerdeZaakUuid",
                    "relatieType": "GERELATEERD"
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        )

        `when`("zaak history is requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/historie",
                testUser = BEHANDELAAR_1
            )

            then("the gerelateerdeZaken history entry shows the zaak identificatie and no old value") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                val gerelateerdeZakenEntry = JSONArray(responseBody)
                    .run { (0 until length()).map(::getJSONObject) }
                    .first { it.getString("attribuutLabel") == "gerelateerdeZaken" }
                gerelateerdeZakenEntry.isNull("oudeWaarde") shouldBe true
                gerelateerdeZakenEntry.getString("nieuweWaarde") shouldBe gerelateerdeZaakIdentificatie
            }
        }
    }

    given("A behandelaar is logged in and a zaak exists that has not been assigned yet") {
        lateinit var zaakUuid: UUID
        lateinit var zaakIdentificatie: String
        zacClient.createZaakAndRetrieve(
            description = ZAAK_DESCRIPTION_1,
            groupId = GROUP_RAADPLEGERS_TEST_1.name,
            groupName = GROUP_RAADPLEGERS_TEST_1.description,
            startDate = DATE_TIME_2024_01_01,
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        ).run {
            JSONObject(bodyAsString).run {
                logger.info { "Response: $this" }
                zaakUuid = getString("uuid").run(UUID::fromString)
                zaakIdentificatie = getString("identificatie")
            }
        }
        // assign the zaak to the current user but to a different group
        val zaakAssignToMeFromListReason = "fakeAssignToMeFromListReason"
        itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/zaken/lijst/toekennen/mij",
            requestBodyAsString = """
                {
                    "zaakUUID" : "$zaakUuid",
                    "groepId" : "${GROUP_BEHANDELAARS_TEST_1.name}",
                    "reden" : "$zaakAssignToMeFromListReason"
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
        }

        `when`("zaak history is requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/historie",
                testUser = BEHANDELAAR_1
            )

            then(
                """
                the response should be successful and contain the expected history items of the zaak 
                in reverse chronological order (most recent change first): 
                1. zaak created
                2. zaak assigned to raadplegers group
                3. zaak status changed to 'Intake' (with additional metadata changes)
                4. zaak assigned to behandelaar (= currently logged-in user)
                5. zaak unassigned from raadplegers group
                6. zaak assigned to behandelaars group
                """
            ) {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringExtraneousFields """
                    [                    
                       {
                          "actie" : "GEKOPPELD",
                          "attribuutLabel" : "Behandelaar",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "nieuweWaarde" : "${GROUP_BEHANDELAARS_TEST_1.description}",
                          "toelichting" : "$zaakAssignToMeFromListReason"
                        }, {
                          "actie" : "ONTKOPPELD",
                          "attribuutLabel" : "Behandelaar",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "oudeWaarde" : "${GROUP_RAADPLEGERS_TEST_1.description}",
                          "toelichting" : "$zaakAssignToMeFromListReason"
                        }, {
                          "actie" : "GEKOPPELD",
                          "attribuutLabel" : "Behandelaar",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "nieuweWaarde" : "${BEHANDELAAR_1.displayName}",
                          "toelichting" : "$zaakAssignToMeFromListReason"
                        }, {
                          "actie" : "ONTKOPPELD",
                          "attribuutLabel" : "Behandelaar",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "oudeWaarde" : "${GROUP_RAADPLEGERS_TEST_1.description}",
                          "toelichting" : "Status gewijzigd"
                        }, {
                          "actie" : "GEWIJZIGD",
                          "attribuutLabel" : "status",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "nieuweWaarde" : "Intake",
                          "toelichting" : "Status gewijzigd"
                        }, {
                          "actie" : "GEWIJZIGD",
                          "attribuutLabel" : "laatstGemuteerd",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "toelichting" : "Status gewijzigd"
                        }, {
                          "actie" : "GEWIJZIGD",
                          "attribuutLabel" : "status",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "toelichting" : "Status gewijzigd"
                        }, {
                          "actie" : "GEKOPPELD",
                          "attribuutLabel" : "Behandelaar",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "nieuweWaarde" : "${GROUP_RAADPLEGERS_TEST_1.description}",
                          "toelichting" : "Aanmaken zaak"
                        }, {
                          "actie" : "AANGEMAAKT",
                          "attribuutLabel" : "zaak",
                          "door" : "${BEHANDELAAR_1.displayName}",
                          "nieuweWaarde" : "$zaakIdentificatie",
                          "toelichting" : "null"
                        }              
                  ]
                """.trimIndent()
                responseBody shouldContainJsonKey("$[0].datumTijd")
            }
        }
    }

    given(
        """
        A zaak whose startdatum, einddatumGepland and communicatiekanaal are changed, to which a BAG address and a
        document are added, and which is then closed with a resultaat
        """
    ) {
        val historyDocumentTitle = "fakeHistoryDocumentTitle"
        val originalEinddatumGepland = DATE_2024_01_01.plusDays(ZAAKTYPE_BPMN_TEST_4_SERVICENORM_DAYS)
        val zaakUuid = zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_BPMN_TEST_4_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2024_01_01,
            communicatiekanaal = COMMUNICATIEKANAAL_TEST_1,
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            JSONObject(bodyAsString).getString("uuid").run(UUID::fromString)
        }
        itestHttpClient.performPatchRequest(
            url = "$ZAC_API_URI/zaken/zaak/$zaakUuid",
            requestBodyAsString = """
                {
                    "zaak": {
                        "startdatum": "$DATE_2024_01_31",
                        "einddatumGepland": "$DATE_2025_01_01",
                        "communicatiekanaal": "$COMMUNICATIEKANAAL_TEST_2"
                    },
                    "reden": "fakeReason"
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
        }
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/bag",
            requestBodyAsString = """
                {
                    "zaakUuid": "$zaakUuid",
                    "zaakobject": {
                        "identificatie": "$BAG_TEST_ADRES_1_IDENTIFICATION",
                        "url": "$BAG_MOCK_BASE_URI/lvbag/individuelebevragingen/v2/adressen/$BAG_TEST_ADRES_1_IDENTIFICATION",
                        "bagObjectType": "ADRES",
                        "woonplaatsNaam": "Amsterdam",
                        "openbareRuimteNaam": "Dam"
                    }
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_NO_CONTENT
        }
        zacClient.createEnkelvoudigInformatieobjectForZaak(
            zaakUUID = zaakUuid,
            fileName = TEST_PDF_FILE_NAME,
            title = historyDocumentTitle,
            fileMediaType = PDF_MEDIA_TYPE,
            vertrouwelijkheidaanduiding = VERTROUWELIJKHEIDAANDUIDING_OPENBAAR,
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
        }
        sleepForOpenZaakUniqueConstraint(1)
        itestHttpClient.performPatchRequest(
            url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/afsluiten",
            requestBodyAsString = """
                {
                    "reden": "fakeReason",
                    "resultaattypeUuid": "$ZAAKTYPE_BPMN_TEST_4_RESULTAATTYPE_AFGEBROKEN_UUID"
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
        }

        `when`("zaak history is requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/historie",
                testUser = BEHANDELAAR_1
            )
            val responseBody = response.bodyAsString
            logger.info { "Response: $responseBody" }
            val historyLines = JSONArray(responseBody).run { (0 until length()).map(::getJSONObject) }
            fun historyLine(attribuutLabel: String, actie: String) =
                historyLines.single { it.getString("attribuutLabel") == attribuutLabel && it.getString("actie") == actie }

            then("the history shows the old and new startdatum, einddatumGepland and communicatiekanaal") {
                response.code shouldBe HTTP_OK
                historyLine("startdatum", "GEWIJZIGD").toString() shouldEqualJsonIgnoringExtraneousFields """
                    {
                        "actie": "GEWIJZIGD",
                        "door": "${BEHANDELAAR_1.displayName}",
                        "oudeWaarde": "${DATE_2024_01_01.format(HISTORY_DATE_FORMATTER)}",
                        "nieuweWaarde": "${DATE_2024_01_31.format(HISTORY_DATE_FORMATTER)}",
                        "toelichting": "fakeReason"
                    }
                """.trimIndent()
                historyLine("einddatumGepland", "GEWIJZIGD").toString() shouldEqualJsonIgnoringExtraneousFields """
                    {
                        "actie": "GEWIJZIGD",
                        "door": "${BEHANDELAAR_1.displayName}",
                        "oudeWaarde": "${originalEinddatumGepland.format(HISTORY_DATE_FORMATTER)}",
                        "nieuweWaarde": "${DATE_2025_01_01.format(HISTORY_DATE_FORMATTER)}",
                        "toelichting": "fakeReason"
                    }
                """.trimIndent()
                historyLine("communicatiekanaalNaam", "GEWIJZIGD").toString() shouldEqualJsonIgnoringExtraneousFields """
                    {
                        "actie": "GEWIJZIGD",
                        "door": "${BEHANDELAAR_1.displayName}",
                        "oudeWaarde": "$COMMUNICATIEKANAAL_TEST_1",
                        "nieuweWaarde": "$COMMUNICATIEKANAAL_TEST_2",
                        "toelichting": "fakeReason"
                    }
                """.trimIndent()
            }

            and("the history shows the BAG address, the document and the resultaat as linked to the zaak") {
                historyLine("objecttype.ADRES", "GEKOPPELD").toString() shouldEqualJsonIgnoringExtraneousFields """
                    {
                        "actie": "GEKOPPELD",
                        "door": "${BEHANDELAAR_1.displayName}",
                        "nieuweWaarde": "$BAG_TEST_ADRES_1_IDENTIFICATION"
                    }
                """.trimIndent()
                historyLine("zaakinformatieobject", "GEKOPPELD").toString() shouldEqualJsonIgnoringExtraneousFields """
                    {
                        "actie": "GEKOPPELD",
                        "door": "${BEHANDELAAR_1.displayName}",
                        "nieuweWaarde": "$historyDocumentTitle"
                    }
                """.trimIndent()
                historyLine("resultaat", "GEKOPPELD").toString() shouldEqualJsonIgnoringExtraneousFields """
                    {
                        "actie": "GEKOPPELD",
                        "door": "${BEHANDELAAR_1.displayName}",
                        "nieuweWaarde": "Afgebroken"
                    }
                """.trimIndent()
            }
        }
    }
})
