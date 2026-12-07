/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZaakHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHANDELAAR_2
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_IDENTIFICATIE
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrder
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrderAndExtraneousFields
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.util.UUID

private const val ROWS_DEFAULT = 10
private const val PAGE_DEFAULT = 0

class ZaakKoppelenRestServiceTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val zaakHelper = ZaakHelper(zacClient)
    val logger = KotlinLogging.logger {}
    val now = System.currentTimeMillis()

    fun readGerelateerdeZaken(zaakUuid: UUID) = zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1).run {
        logger.info { "Response: $bodyAsString" }
        code shouldBe HTTP_OK
        JSONObject(bodyAsString).getJSONArray("gerelateerdeZaken")
    }

    given("Two zaken have been created and indexed and the behandelaar for domain test 1 is logged in") {
        val zaakDescription = "${ZaakKoppelenRestServiceTest::class.simpleName}-listingsearchresults1-$now"
        val toBeLinkedZaakDescription = "${ZaakKoppelenRestServiceTest::class.simpleName}-listingsearchresults2-$now"
        val (zaakIdentification, zaakUuid) = zaakHelper.createZaak(
            zaakDescription = zaakDescription,
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            group = GROUP_BEHANDELAARS_TEST_1,
            startDate = DATE_TIME_2000_01_01,
            indexZaak = true,
            testUser = BEHANDELAAR_1
        )
        val (teKoppelenZaakIdentification, teKoppelenZaakUuid) = zaakHelper.createZaak(
            zaakDescription = toBeLinkedZaakDescription,
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_3_UUID,
            group = GROUP_BEHANDELAARS_TEST_1,
            startDate = DATE_TIME_2000_01_01,
            indexZaak = true,
            testUser = BEHANDELAAR_1
        )

        `when`(
            """
            searching for a DEELZAAK linkable zaken on the first created zaak for the
            'to be linked' zaak identifier
            """.trimIndent()
        ) {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zaken/gekoppelde-zaken/$zaakUuid/zoek-koppelbare-zaken",
                requestBodyAsString = """
                    {
                      "zoekZaakIdentifier": "$teKoppelenZaakIdentification",
                      "relationType": "DEELZAAK",
                      "rows": $ROWS_DEFAULT,
                      "page": $PAGE_DEFAULT
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then("it returns the 'to be linked' zaak as linkable zaak") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringOrder """
                    {
                      "foutmelding" : "",
                      "resultaten" : [ {
                        "id" : "$teKoppelenZaakUuid",
                        "identificatie" : "$teKoppelenZaakIdentification",
                        "isZaakspecifiekGeautoriseerd" : false,
                        "omschrijving" : "$toBeLinkedZaakDescription",
                        "statustypeOmschrijving" : "Intake",
                        "type" : "ZAAK",
                        "zaaktypeOmschrijving" : "$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION"
                      } ],
                      "totaal" : 1,
                      "filters" : { }
                    }
                """.trimIndent()
            }
        }

        `when`(
            """
            searching for a HOOFDZAAK linkable zaken on the first created zaak for the
            'to be linked' zaak identifier
            """.trimIndent()
        ) {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zaken/gekoppelde-zaken/$zaakUuid/zoek-koppelbare-zaken",
                requestBodyAsString = """
                    {
                      "zoekZaakIdentifier": "$teKoppelenZaakIdentification",
                      "relationType": "HOOFDZAAK",
                      "rows": $ROWS_DEFAULT,
                      "page": $PAGE_DEFAULT
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then(
                """
                it returns the 'to be linked' zaak as not linkable because its zaaktype does not allow
                deelzaken of the zaaktype of the first created zaak
                """.trimIndent()
            ) {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringOrder """
                    {
                      "foutmelding" : "",
                      "resultaten" : [ {
                        "id" : "$teKoppelenZaakUuid",
                        "identificatie" : "$teKoppelenZaakIdentification",
                        "isZaakspecifiekGeautoriseerd" : false,
                        "nietKoppelbaarReden" : "ZAAKTYPE_DOES_NOT_ALLOW_DEELZAAK",
                        "omschrijving" : "$toBeLinkedZaakDescription",
                        "statustypeOmschrijving" : "Intake",
                        "type" : "ZAAK",
                        "zaaktypeOmschrijving" : "$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION"
                      } ],
                      "totaal" : 1,
                      "filters" : { }
                    }
                """.trimIndent()
            }
        }

        `when`("the zaak that the search rejected as hoofdzaak is linked as hoofdzaak anyway") {
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/zaken/zaak/koppel",
                requestBodyAsString = """
                    {
                        "zaakUuid": "$zaakUuid",
                        "teKoppelenZaakUuid": "$teKoppelenZaakUuid",
                        "relatieType": "HOOFDZAAK"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then("the link is refused") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("a raadpleger, who may not link zaken, links the zaken") {
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/zaken/zaak/koppel",
                requestBodyAsString = """
                    {
                        "zaakUuid": "$teKoppelenZaakUuid",
                        "teKoppelenZaakUuid": "$zaakUuid",
                        "relatieType": "HOOFDZAAK"
                    }
                """.trimIndent(),
                testUser = RAADPLEGER_1
            )

            then("the link is refused") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("link the first created zaak as hoofdzaak to the 'to be linked' created zaak") {
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/zaken/zaak/koppel",
                requestBodyAsString = """
                    {
                        "zaakUuid": "$teKoppelenZaakUuid",
                        "teKoppelenZaakUuid": "$zaakUuid",
                        "relatieType": "HOOFDZAAK"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1,
            )

            then("successfully links the zaken") {
                response.code shouldBe HTTP_NO_CONTENT
            }
        }

        `when`("a raadpleger, who may not link zaken, unlinks the linked zaken") {
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/zaken/zaak/ontkoppel",
                requestBodyAsString = """
                    {
                        "zaakUuid": "$teKoppelenZaakUuid",
                        "gekoppeldeZaakIdentificatie": "$zaakIdentification",
                        "relatieType": "HOOFDZAAK",
                        "reden": "fakeReason"
                    }
                """.trimIndent(),
                testUser = RAADPLEGER_1
            )

            then("the unlink is refused") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }
    }

    given("Another two zaken have been created and indexed and the behandelaar for domain test 1 is logged in") {
        val zaakDescription = "${ZaakKoppelenRestServiceTest::class.simpleName}-listingsearchresults1-$now"
        val toBeLinkedZaakDescription = "${ZaakKoppelenRestServiceTest::class.simpleName}-listingsearchresults2-$now"
        val (zaakIdentification, zaakUuid) = zaakHelper.createZaak(
            zaakDescription = zaakDescription,
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            group = GROUP_BEHANDELAARS_TEST_1,
            startDate = DATE_TIME_2000_01_01,
            indexZaak = true,
            testUser = BEHANDELAAR_1
        )
        val (teKoppelenZaakIdentification, teKoppelenZaakUuid) = zaakHelper.createZaak(
            zaakDescription = toBeLinkedZaakDescription,
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_3_UUID,
            group = GROUP_BEHANDELAARS_TEST_1,
            startDate = DATE_TIME_2000_01_01,
            indexZaak = true,
            testUser = BEHANDELAAR_1
        )

        `when`(
            """
            searching for a GERELATEERD linkable zaken on the first created zaak for the
            'to be linked' zaak identifier
            """.trimIndent()
        ) {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zaken/gekoppelde-zaken/$zaakUuid/zoek-koppelbare-zaken",
                requestBodyAsString = """
                    {
                      "zoekZaakIdentifier": "$teKoppelenZaakIdentification",
                      "relationType": "GERELATEERD",
                      "rows": $ROWS_DEFAULT,
                      "page": $PAGE_DEFAULT
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then("it returns the 'to be linked' zaak as linkable zaak") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringOrder """
                    {
                      "foutmelding" : "",
                      "resultaten" : [ {
                        "id" : "$teKoppelenZaakUuid",
                        "identificatie" : "$teKoppelenZaakIdentification",
                        "isZaakspecifiekGeautoriseerd" : false,
                        "omschrijving" : "$toBeLinkedZaakDescription",
                        "statustypeOmschrijving" : "Intake",
                        "type" : "ZAAK",
                        "zaaktypeOmschrijving" : "$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION"
                      } ],
                      "totaal" : 1,
                      "filters" : { }
                    }
                """.trimIndent()
            }
        }

        `when`("the 'to be linked' zaak is linked to the first created zaak as gerelateerde zaak") {
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/zaken/zaak/koppel",
                requestBodyAsString = """
                    {
                        "zaakUuid": "$teKoppelenZaakUuid",
                        "teKoppelenZaakUuid": "$zaakUuid",
                        "relatieType": "GERELATEERD"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1,
            )

            then("successfully links the zaken") {
                response.code shouldBe HTTP_NO_CONTENT
                readGerelateerdeZaken(teKoppelenZaakUuid).run {
                    length() shouldBe 1
                    getJSONObject(0).getString("identificatie") shouldBe zaakIdentification
                    getJSONObject(0).getString("relatieType") shouldBe "GERELATEERD"
                }
            }
        }

        `when`("the gerelateerde zaak is unlinked") {
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/zaken/zaak/ontkoppel",
                requestBodyAsString = """
                    {
                        "zaakUuid": "$teKoppelenZaakUuid",
                        "gekoppeldeZaakIdentificatie": "$zaakIdentification",
                        "relatieType": "GERELATEERD",
                        "reden": "fakeReason"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then("the zaak no longer has a gerelateerde zaak") {
                response.code shouldBe HTTP_NO_CONTENT
                readGerelateerdeZaken(teKoppelenZaakUuid).length() shouldBe 0
            }
        }
    }

    given("A behandelaar user that is authorised for zaaktypes in domain test 2 only is logged-in") {
        lateinit var responseBody: String

        `when`("listing zaaktypen available for linking") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaken/gekoppelde-zaken/zaaktypen",
                testUser = BEHANDELAAR_2
            )
            then("the response should be a 200 HTTP response") {
                responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
            }
            and("the response body should contain only the zaaktypes for which the user is authorized") {
                responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                    [
                      {
                        "doel": "$ZAAKTYPE_CMMN_TEST_1_DESCRIPTION",
                        "identificatie": "$ZAAKTYPE_CMMN_TEST_1_IDENTIFICATIE",
                        "omschrijving": "$ZAAKTYPE_CMMN_TEST_1_DESCRIPTION"
                      }
                    ]
                    """.trimIndent()
            }
        }
    }
})
