/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.bpmn

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_5_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import org.json.JSONObject
import java.net.HttpURLConnection
import java.util.UUID

/**
 * Tests that BPMN process delegates return HTTP 403 Forbidden when called without the required permissions.
 */
class BpmnDelegateAuthorisationTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient()
    val logger = KotlinLogging.logger {}

    given("Users attempt BPMN process actions without the required permissions") {
        lateinit var bpmnZaakUuid: UUID
        lateinit var zaakIdentificatie: String

        `when`("zaak is created for sendEmailAfterClosingZaak") {
            val response = zacClient.createZaakAndRetrieve(
                zaakTypeUUID = ZAAKTYPE_BPMN_TEST_5_UUID,
                groupId = GROUP_BEHANDELAARS_TEST_1.name,
                groupName = GROUP_BEHANDELAARS_TEST_1.description,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName,
                startDate = DATE_TIME_2000_01_01,
                testUser = BEHANDELAAR_1
            )

            then("response is ok") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HttpURLConnection.HTTP_OK
                JSONObject(responseBody).run {
                    getJSONObject("zaakdata").run {
                        bpmnZaakUuid = getString("zaakUUID").run(UUID::fromString)
                        zaakIdentificatie = getString("zaakIdentificatie")
                    }
                }
            }
        }

        `when`("the 'chooseTestProcess' form is submitted for sendEmailAfterClosingZaak") {
            val takenResponse = zacClient.submitFormDataRaw(
                bpmnZaakUuid = bpmnZaakUuid,
                taakData = """
                   {
                     "testProcess":"sendEmailAfterClosingZaak"
                   }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then("process task returns forbidden") {
                takenResponse.code shouldBe HttpURLConnection.HTTP_FORBIDDEN
                logger.info { "Cannot complete task for zaak $zaakIdentificatie because it is forbidden" }
            }
        }

        `when`("zaak is created for resumeZaakWhichIsNotSuspended") {
            val response = zacClient.createZaakAndRetrieve(
                zaakTypeUUID = ZAAKTYPE_BPMN_TEST_5_UUID,
                groupId = GROUP_BEHANDELAARS_TEST_1.name,
                groupName = GROUP_BEHANDELAARS_TEST_1.description,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName,
                startDate = DATE_TIME_2000_01_01,
                testUser = BEHANDELAAR_1
            )

            then("response is ok") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HttpURLConnection.HTTP_OK
                JSONObject(responseBody).run {
                    getJSONObject("zaakdata").run {
                        bpmnZaakUuid = getString("zaakUUID").run(UUID::fromString)
                        zaakIdentificatie = getString("zaakIdentificatie")
                    }
                }
            }
        }

        `when`("the 'chooseTestProcess' form is submitted for resumeZaakWhichIsNotSuspended") {
            val takenResponse = zacClient.submitFormDataRaw(
                bpmnZaakUuid = bpmnZaakUuid,
                taakData = """
                   {
                     "testProcess":"resumeZaakWhichIsNotSuspended"
                   }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then("process task returns forbidden") {
                takenResponse.code shouldBe HttpURLConnection.HTTP_FORBIDDEN
                logger.info { "Cannot complete task for zaak $zaakIdentificatie because it is forbidden" }
            }
        }

        `when`("zaak is created for assignZaak") {
            val response = zacClient.createZaakAndRetrieve(
                zaakTypeUUID = ZAAKTYPE_BPMN_TEST_5_UUID,
                groupId = GROUP_BEHANDELAARS_TEST_1.name,
                groupName = GROUP_BEHANDELAARS_TEST_1.description,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName,
                startDate = DATE_TIME_2000_01_01,
                testUser = BEHANDELAAR_1
            )

            then("response is ok") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HttpURLConnection.HTTP_OK
                JSONObject(responseBody).run {
                    getJSONObject("zaakdata").run {
                        bpmnZaakUuid = getString("zaakUUID").run(UUID::fromString)
                        zaakIdentificatie = getString("zaakIdentificatie")
                    }
                }
            }
        }

        `when`("a behandelaar submits the form for assignZaak, which closes the zaak before it assigns it") {
            val takenResponse = zacClient.submitFormDataRaw(
                bpmnZaakUuid = bpmnZaakUuid,
                taakData = """
                   {
                     "testProcess":"assignZaak"
                   }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then("process task returns forbidden") {
                takenResponse.code shouldBe HttpURLConnection.HTTP_FORBIDDEN
                logger.info { "Cannot complete task for zaak $zaakIdentificatie because it is forbidden" }
            }

            and("the zaak is closed and still assigned to the original group") {
                val zaakResponse = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$bpmnZaakUuid",
                    testUser = BEHANDELAAR_1
                )
                zaakResponse.code shouldBe HttpURLConnection.HTTP_OK
                with(JSONObject(zaakResponse.bodyAsString)) {
                    getBoolean("isOpen") shouldBe false
                    getJSONObject("groep").getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                }
            }
        }
    }
})
