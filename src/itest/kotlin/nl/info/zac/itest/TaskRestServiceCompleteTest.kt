/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldBeJsonObject
import io.kotest.assertions.json.shouldContainJsonKeyValue
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ResponseContent
import nl.info.zac.itest.client.TaskHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.TEST_TXT_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.TEXT_MEDIA_TYPE
import nl.info.zac.itest.config.ItestConfiguration.VERTROUWELIJKHEIDAANDUIDING_OPENBAAR
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.util.todayInZac
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_OK
import java.time.LocalDate
import java.util.UUID

class TaskRestServiceCompleteTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient()
    val taskHelper = TaskHelper(zacClient)

    fun createZaak(): Pair<UUID, String> = zacClient.createZaakAndRetrieve(
        zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
        groupId = GROUP_BEHANDELAARS_TEST_1.name,
        groupName = GROUP_BEHANDELAARS_TEST_1.description,
        startDate = DATE_TIME_2000_01_01,
        testUser = BEHANDELAAR_1
    ).run {
        logger.info { "Response: $bodyAsString" }
        code shouldBe HTTP_OK
        JSONObject(bodyAsString).run { UUID.fromString(getString("uuid")) to getString("identificatie") }
    }

    suspend fun startTask(zaakUuid: UUID, zaakIdentificatie: String) =
        taskHelper.startAanvullendeInformatieTaskForZaak(
            zaakUuid = zaakUuid,
            zaakIdentificatie = zaakIdentificatie,
            fatalDate = todayInZac().plusWeeks(1),
            group = GROUP_BEHANDELAARS_TEST_1,
            testUser = BEHANDELAAR_1
        )

    fun completeOnlyTask(zaakUuid: UUID, taakdata: Map<String, String>): ResponseContent {
        val task = itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/taken/zaak/$zaakUuid",
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
            JSONArray(bodyAsString).getJSONObject(0)
        }
        taakdata.forEach(task.getJSONObject("taakdata")::put)
        return itestHttpClient.performPatchRequest(
            url = "$ZAC_API_URI/taken/complete",
            requestBodyAsString = task.toString(),
            testUser = BEHANDELAAR_1
        )
    }

    fun readZaak(zaakUuid: UUID) = zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1).run {
        logger.info { "Response: $bodyAsString" }
        code shouldBe HTTP_OK
        JSONObject(bodyAsString)
    }

    given(
        """A zaak has been created,
            two 'Aanvullende informatie' tasks have been started,
            and a behandelaar is logged in"""
    ) {
        lateinit var zaakUuid: String
        lateinit var zaakIdentification: String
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
                zaakUuid = getString("uuid")
                zaakIdentification = getString("identificatie")
            }
        }
        taskHelper.startAanvullendeInformatieTaskForZaak(
            zaakUuid = zaakUuid.let(UUID::fromString),
            zaakIdentificatie = zaakIdentification,
            fatalDate = todayInZac().plusWeeks(1),
            group = GROUP_BEHANDELAARS_TEST_1,
            testUser = BEHANDELAAR_1
        )
        taskHelper.startAanvullendeInformatieTaskForZaak(
            zaakUuid = zaakUuid.let(UUID::fromString),
            zaakIdentificatie = zaakIdentification,
            fatalDate = todayInZac().plusWeeks(1),
            group = GROUP_BEHANDELAARS_TEST_1,
            testUser = BEHANDELAAR_1
        )
        lateinit var taskArray: JSONArray

        `when`("the get tasks for a zaak endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/taken/zaak/$zaakUuid",
                testUser = BEHANDELAAR_1
            )

            then("the list with tasks for this zaak is returned") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                taskArray = JSONArray(responseBody)
            }
        }

        `when`("first 'Aanvullende informatie' task is completed") {
            val taskObject = taskArray.getJSONObject(0)
            taskObject.put("toelichting", "completed")
            taskObject.put("status", "AFGEROND")
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/taken/complete",
                requestBodyAsString = taskObject.toString(),
                testUser = BEHANDELAAR_1
            )

            then("the taken toelichting and status are updated") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody.shouldBeJsonObject()
                responseBody.shouldContainJsonKeyValue("toelichting", "completed")
                responseBody.shouldContainJsonKeyValue("status", "AFGEROND")
            }

            and("the zaak status remains in `aanvullende informatie`") {
                val response = zacClient.retrieveZaak(zaakIdentification, BEHANDELAAR_1)
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody.shouldContainJsonKeyValue("$.status.naam", "Wacht op aanvullende informatie")
            }
        }

        `when`("a raadpleger, who may not change tasks, completes the second task") {
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/taken/complete",
                requestBodyAsString = taskArray.getJSONObject(1).toString(),
                testUser = RAADPLEGER_1
            )

            then("the request is refused") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }
    }

    given("A suspended zaak with an 'Aanvullende informatie' task") {
        val suspensionDays = 5L
        val (zaakUuid, zaakIdentificatie) = createZaak()
        startTask(zaakUuid, zaakIdentificatie)
        val zaakBeforeSuspension = readZaak(zaakUuid)
        val fatalDate = LocalDate.parse(zaakBeforeSuspension.getString("uiterlijkeEinddatumAfdoening"))
        itestHttpClient.performPatchRequest(
            url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/suspend",
            requestBodyAsString = """{ "reason": "fakeSuspensionReason", "numberOfDays": $suspensionDays }""",
            testUser = BEHANDELAAR_1
        ).code shouldBe HTTP_OK
        readZaak(zaakUuid).getString("uiterlijkeEinddatumAfdoening") shouldBe
            fatalDate.plusDays(suspensionDays).toString()

        `when`("the task is completed with the request to resume the zaak") {
            val response = completeOnlyTask(zaakUuid, mapOf("zaakHervatten" to "true"))

            then("the zaak is resumed on the day of its suspension, so that it has its earlier dates again") {
                response.code shouldBe HTTP_OK
                with(readZaak(zaakUuid)) {
                    getBoolean("isOpgeschort") shouldBe false
                    getString("uiterlijkeEinddatumAfdoening") shouldBe fatalDate.toString()
                    optString("einddatumGepland") shouldBe zaakBeforeSuspension.optString("einddatumGepland")
                }
            }
        }
    }

    given("A zaak with a document and a task") {
        val (zaakUuid, zaakIdentificatie) = createZaak()
        val documentUuid = zacClient.createEnkelvoudigInformatieobjectForZaak(
            zaakUUID = zaakUuid,
            fileName = TEST_TXT_FILE_NAME,
            fileMediaType = TEXT_MEDIA_TYPE,
            vertrouwelijkheidaanduiding = VERTROUWELIJKHEIDAANDUIDING_OPENBAAR,
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).getString("uuid")
        }
        startTask(zaakUuid, zaakIdentificatie)

        `when`("the task is completed with the document sent by post") {
            val verzenddatum = todayInZac()
            val response = completeOnlyTask(
                zaakUuid,
                mapOf("documentenVerzendenPost" to documentUuid, "verzenddatum" to verzenddatum.toString())
            )

            then("the document has the verzenddatum") {
                response.code shouldBe HTTP_OK
                itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/informatieobjecten/informatieobject/$documentUuid",
                    testUser = BEHANDELAAR_1
                ).run {
                    logger.info { "Response: $bodyAsString" }
                    code shouldBe HTTP_OK
                    JSONObject(bodyAsString).getString("verzenddatum") shouldBe verzenddatum.toString()
                }
            }
        }
    }
})
