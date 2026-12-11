/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldContainJsonKeyValue
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.TaskHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.config.TestUser
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_OK
import java.time.LocalDate
import java.util.UUID

/**
 * Tests extending a zaak.
 */
@Suppress("MagicNumber")
class ZaakRestServiceExtensionTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val taskHelper = TaskHelper(zacClient)
    val logger = KotlinLogging.logger {}

    given(
        """A zaak exists which has not been extended yet and has an open task that is due on its fatal date,
            and a behandelaar is logged in"""
    ) {
        lateinit var zaakUuid: UUID
        lateinit var zaakIdentificatie: String
        lateinit var zaakFatalDate: LocalDate
        zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2000_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).run {
                zaakUuid = getString("uuid").run(UUID::fromString)
                zaakIdentificatie = getString("identificatie")
                zaakFatalDate = getString("uiterlijkeEinddatumAfdoening").run(LocalDate::parse)
            }
        }
        val taskId = taskHelper.startAanvullendeInformatieTaskForZaak(
            zaakUuid = zaakUuid,
            zaakIdentificatie = zaakIdentificatie,
            fatalDate = zaakFatalDate,
            group = GROUP_BEHANDELAARS_TEST_1,
            testUser = BEHANDELAAR_1
        )
        val daysExtended = 3
        val reason = "fakeReason"

        fun extendZaak(testUser: TestUser) = itestHttpClient.performPatchRequest(
            url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/verlenging",
            requestBodyAsString = """
                {
                    "redenVerlenging": "$reason",
                    "duurDagen": $daysExtended,
                    "shouldTakenVerlengen": true
                }
            """.trimIndent(),
            testUser = testUser
        )

        fun readTaskDueDate() = itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/taken/$taskId",
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).getString("fataledatum").run(LocalDate::parse)
        }

        `when`("a raadpleger, who may not extend zaken, extends the zaak") {
            val response = extendZaak(RAADPLEGER_1)

            then("the extension is refused") {
                logger.info { "Response: ${response.bodyAsString}" }
                response.code shouldBe HTTP_FORBIDDEN
            }

            and("the zaak is not extended and the task keeps its due date") {
                zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1).run {
                    code shouldBe HTTP_OK
                    bodyAsString.shouldContainJsonKeyValue("isVerlengd", false)
                }
                readTaskDueDate() shouldBe zaakFatalDate
            }
        }

        `when`("the zaak is extended together with its open tasks") {
            val response = extendZaak(BEHANDELAAR_1)

            then(
                """the response should be OK and the returned zaak should be extended"""
            ) {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                with(responseBody) {
                    shouldContainJsonKeyValue("redenVerlenging", reason)
                    shouldContainJsonKeyValue("duurVerlenging", "$daysExtended dagen")
                }
            }

            and("the due date of the open task is extended by the same number of days") {
                readTaskDueDate() shouldBe zaakFatalDate.plusDays(daysExtended.toLong())
            }
        }
    }
})
