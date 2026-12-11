/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.bpmn

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldContainJsonKeyValue
import io.kotest.assertions.json.shouldNotContainJsonKey
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ResponseContent
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEHANDELD_ARCHIEFACTIETERMIJN_YEARS
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEHANDELD_OMSCHRIJVING
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_ARCHIEFACTIETERMIJN_YEARS
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_6_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RECORDMANAGER_1
import nl.info.zac.itest.config.TestUser
import nl.info.zac.itest.util.ZAC_ZONE
import nl.info.zac.itest.util.sleepForOpenZaakUniqueConstraint
import nl.info.zac.itest.util.todayInZac
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.format.DateTimeFormatter
import java.util.UUID

private const val BRONDATUM_MONTHS_IN_FUTURE = 3L
private val BRONDATUM_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'00:00:00.000XXX")

class BpmnZaakBrondatumArchiveTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient()
    val logger = KotlinLogging.logger {}

    fun createBpmnZaak(): UUID =
        zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_BPMN_TEST_6_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2000_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            val responseBody = bodyAsString
            logger.info { "Response: $responseBody" }
            code shouldBe HTTP_OK
            JSONObject(responseBody).getJSONObject("zaakdata").getString("zaakUUID").let(UUID::fromString)
        }

    fun submitCloseZaakForm(zaakUuid: UUID, resultaattypeOmschrijving: String, brondatumJson: String?): ResponseContent {
        sleepForOpenZaakUniqueConstraint(1)
        val brondatumField = brondatumJson?.let { """, "ZK_Brondatum": $it""" }.orEmpty()
        return zacClient.submitFormDataRaw(
            bpmnZaakUuid = zaakUuid,
            taakData = """{ "ZK_Result": "$resultaattypeOmschrijving"$brondatumField }""",
            testUser = BEHANDELAAR_1
        ).also { logger.info { "Response: ${it.bodyAsString}" } }
    }

    fun retrieveZaak(zaakUuid: UUID, testUser: TestUser = RECORDMANAGER_1): String =
        zacClient.retrieveZaak(zaakUuid, testUser).run {
            val responseBody = bodyAsString
            logger.info { "Response: $responseBody" }
            code shouldBe HTTP_OK
            responseBody
        }

    given("A BPMN zaak of a zaaktype with a resultaattype with afleidingswijze 'Eigenschap'") {
        val zaakUuid = createBpmnZaak()

        `when`("the process closes the zaak with that resultaattype and without a brondatum") {
            val response = submitCloseZaakForm(zaakUuid, ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING, null)

            then("the zaak is closed today without a brondatum and without an archiefactiedatum") {
                response.code shouldBe HTTP_OK
                retrieveZaak(zaakUuid).run {
                    shouldContainJsonKeyValue("isOpen", false)
                    shouldContainJsonKeyValue("einddatum", todayInZac().toString())
                    shouldContainJsonKeyValue(
                        "$.resultaat.resultaattype.naam",
                        ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING
                    )
                    shouldNotContainJsonKey("startdatumBewaartermijn")
                    shouldNotContainJsonKey("archiefActiedatum")
                }
            }

            and("a recordmanager may set the brondatum") {
                retrieveZaak(zaakUuid).shouldContainJsonKeyValue("$.rechten.canBrondatumZetten", true)
            }

            and("a behandelaar may not set the brondatum") {
                retrieveZaak(zaakUuid, BEHANDELAAR_1).shouldContainJsonKeyValue("$.rechten.canBrondatumZetten", false)
            }
        }

        `when`("the recordmanager sets a brondatum on the closed zaak") {
            val brondatum = todayInZac().plusMonths(BRONDATUM_MONTHS_IN_FUTURE)
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/brondatum",
                requestBodyAsString = """{ "brondatum": "${brondatum.atStartOfDay(ZAC_ZONE).format(BRONDATUM_FORMATTER)}" }""",
                testUser = RECORDMANAGER_1
            )

            then("the zaak stays closed with the same resultaat and its archiefactiedatum is brondatum + bewaartermijn") {
                response.code shouldBe HTTP_NO_CONTENT
                retrieveZaak(zaakUuid).run {
                    shouldContainJsonKeyValue("isOpen", false)
                    shouldContainJsonKeyValue(
                        "$.resultaat.resultaattype.naam",
                        ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING
                    )
                    shouldContainJsonKeyValue("startdatumBewaartermijn", brondatum.toString())
                    shouldContainJsonKeyValue(
                        "archiefActiedatum",
                        brondatum.plusYears(ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_ARCHIEFACTIETERMIJN_YEARS)
                            .toString()
                    )
                }
            }

            and("the recordmanager may no longer set the brondatum") {
                retrieveZaak(zaakUuid).shouldContainJsonKeyValue("$.rechten.canBrondatumZetten", false)
            }
        }
    }

    given("A second BPMN zaak of a zaaktype with a resultaattype with afleidingswijze 'Eigenschap'") {
        val zaakUuid = createBpmnZaak()

        `when`("the process closes the zaak with that resultaattype and an empty brondatum") {
            val response = submitCloseZaakForm(zaakUuid, ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING, "\"\"")

            then("the zaak is closed without a brondatum and without an archiefactiedatum") {
                response.code shouldBe HTTP_OK
                retrieveZaak(zaakUuid).run {
                    shouldContainJsonKeyValue("isOpen", false)
                    shouldNotContainJsonKey("startdatumBewaartermijn")
                    shouldNotContainJsonKey("archiefActiedatum")
                }
            }
        }
    }

    given("A third BPMN zaak of a zaaktype with a resultaattype with afleidingswijze 'Eigenschap'") {
        val zaakUuid = createBpmnZaak()
        val brondatum = todayInZac().plusMonths(BRONDATUM_MONTHS_IN_FUTURE)

        `when`("the process closes the zaak with that resultaattype and a brondatum in the future as a date-time") {
            val response = submitCloseZaakForm(
                zaakUuid,
                ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING,
                "\"${brondatum.atStartOfDay(ZAC_ZONE).toOffsetDateTime()}\""
            )

            then("the zaak is closed today and its archiefactiedatum is brondatum + bewaartermijn") {
                response.code shouldBe HTTP_OK
                retrieveZaak(zaakUuid).run {
                    shouldContainJsonKeyValue("isOpen", false)
                    shouldContainJsonKeyValue("einddatum", todayInZac().toString())
                    shouldContainJsonKeyValue("startdatumBewaartermijn", brondatum.toString())
                    shouldContainJsonKeyValue(
                        "archiefActiedatum",
                        brondatum.plusYears(ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_ARCHIEFACTIETERMIJN_YEARS)
                            .toString()
                    )
                }
            }

            and("the recordmanager may not set the brondatum again") {
                retrieveZaak(zaakUuid).shouldContainJsonKeyValue("$.rechten.canBrondatumZetten", false)
            }
        }
    }

    given("A fourth BPMN zaak of a zaaktype with a resultaattype with afleidingswijze 'Eigenschap'") {
        val zaakUuid = createBpmnZaak()

        `when`("the process closes the zaak with that resultaattype and a brondatum before today") {
            val response = submitCloseZaakForm(
                zaakUuid,
                ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING,
                "\"${todayInZac().minusDays(1)}\""
            )

            then("closing the zaak is refused because the brondatum may not be before the einddatum") {
                response.code shouldBe HTTP_BAD_REQUEST
                response.bodyAsString shouldContain "msg.error.brondatum.cannot.be.before.end.date"
            }

            and("the zaak stays open without a resultaat and without a brondatum") {
                retrieveZaak(zaakUuid).run {
                    shouldContainJsonKeyValue("isOpen", true)
                    shouldNotContainJsonKey("resultaat")
                    shouldNotContainJsonKey("startdatumBewaartermijn")
                }
            }
        }
    }

    given("A fifth BPMN zaak of a zaaktype with a resultaattype with afleidingswijze 'Eigenschap'") {
        val zaakUuid = createBpmnZaak()

        `when`("the process closes the zaak with that resultaattype and a brondatum that is not an ISO date") {
            val response = submitCloseZaakForm(
                zaakUuid,
                ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING,
                "\"${todayInZac().plusMonths(BRONDATUM_MONTHS_IN_FUTURE).format(DateTimeFormatter.BASIC_ISO_DATE)}\""
            )

            then("closing the zaak is refused because the brondatum is not a valid date") {
                response.code shouldBe HTTP_BAD_REQUEST
                response.bodyAsString shouldContain "msg.error.brondatum.invalid"
            }

            and("the zaak stays open without a resultaat and without a brondatum") {
                retrieveZaak(zaakUuid).run {
                    shouldContainJsonKeyValue("isOpen", true)
                    shouldNotContainJsonKey("resultaat")
                    shouldNotContainJsonKey("startdatumBewaartermijn")
                }
            }
        }
    }

    given("A BPMN zaak of a zaaktype with a resultaattype with afleidingswijze 'Afgehandeld'") {
        val zaakUuid = createBpmnZaak()

        `when`("the process closes the zaak with that resultaattype") {
            val response = submitCloseZaakForm(zaakUuid, ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEHANDELD_OMSCHRIJVING, null)

            then("the zaak is closed today and its archiefactiedatum is einddatum + bewaartermijn") {
                response.code shouldBe HTTP_OK
                val today = todayInZac()
                retrieveZaak(zaakUuid).run {
                    shouldContainJsonKeyValue("isOpen", false)
                    shouldContainJsonKeyValue("einddatum", today.toString())
                    shouldContainJsonKeyValue("startdatumBewaartermijn", today.toString())
                    shouldContainJsonKeyValue(
                        "archiefActiedatum",
                        today.plusYears(ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEHANDELD_ARCHIEFACTIETERMIJN_YEARS)
                            .toString()
                    )
                }
            }

            and("the recordmanager may not set the brondatum") {
                retrieveZaak(zaakUuid).shouldContainJsonKeyValue("$.rechten.canBrondatumZetten", false)
            }
        }
    }

    given("A second BPMN zaak of a zaaktype with a resultaattype with afleidingswijze 'Afgehandeld'") {
        val zaakUuid = createBpmnZaak()
        val brondatum = todayInZac().plusMonths(BRONDATUM_MONTHS_IN_FUTURE)

        `when`("the process closes the zaak with that resultaattype and a brondatum") {
            val response = submitCloseZaakForm(
                zaakUuid,
                ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEHANDELD_OMSCHRIJVING,
                "\"$brondatum\""
            )

            then("the brondatum is ignored and the archiefactiedatum is einddatum + bewaartermijn") {
                response.code shouldBe HTTP_OK
                val today = todayInZac()
                retrieveZaak(zaakUuid).run {
                    shouldContainJsonKeyValue("isOpen", false)
                    shouldContainJsonKeyValue("startdatumBewaartermijn", today.toString())
                    shouldContainJsonKeyValue(
                        "archiefActiedatum",
                        today.plusYears(ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEHANDELD_ARCHIEFACTIETERMIJN_YEARS)
                            .toString()
                    )
                }
            }
        }
    }
})
