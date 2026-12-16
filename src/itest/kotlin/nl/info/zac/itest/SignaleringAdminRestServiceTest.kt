/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldBeJsonArray
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_2024_01_01
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2024_01_01
import nl.info.zac.itest.config.ItestConfiguration.GREENMAIL_API_URI
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_URI
import nl.info.zac.itest.config.ItestConfiguration.TEST_AANVULLENDE_INFORMATIE_EMAIL
import nl.info.zac.itest.config.ItestConfiguration.TEST_AANVULLENDE_INFORMATIE_MAIL_BODY
import nl.info.zac.itest.config.ItestConfiguration.TEST_GEMEENTE_EMAIL_ADDRESS
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_DESCRIPTION_1
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAC_INTERNAL_ENDPOINTS_API_KEY
import nl.info.zac.itest.util.sleepForOpenZaakUniqueConstraint
import okhttp3.Headers
import okhttp3.Headers.Companion.toHeaders
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

@Isolate
class SignaleringAdminRestServiceTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient()

    fun createZaakWithOverdueTaskAssignedToBehandelaar(): Pair<UUID, String> {
        lateinit var zaakUuid: UUID
        lateinit var zaakIdentification: String
        zacClient.createZaakAndRetrieve(
            description = ZAAK_DESCRIPTION_1,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2024_01_01,
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        ).run {
            JSONObject(bodyAsString).run {
                zaakIdentification = getString("identificatie")
                zaakUuid = getString("uuid").run(UUID::fromString)
            }
        }

        val getHumanTaskPlanItemsResponse = itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/planitems/zaak/$zaakUuid/humanTaskPlanItems",
            testUser = BEHANDELAAR_1
        )
        val getHumanTaskPlanItemsResponseBody = getHumanTaskPlanItemsResponse.bodyAsString
        logger.info { "Response: $getHumanTaskPlanItemsResponseBody" }
        getHumanTaskPlanItemsResponse.code shouldBe HTTP_OK
        getHumanTaskPlanItemsResponseBody.shouldBeJsonArray()
        val humanTaskItemId = JSONArray(getHumanTaskPlanItemsResponseBody).getJSONObject(0).getString("id")
        // wait for OpenZaak to accept this request
        sleepForOpenZaakUniqueConstraint(1)
        val fataleDatum = DATE_2024_01_01.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        // start a task and assign it to the currently logged-in user (i.e. 'myself')
        val doHumanTaskPlanItemResponse = itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/planitems/doHumanTaskPlanItem",
            requestBodyAsString = """
                {
                    "planItemInstanceId": "$humanTaskItemId",
                    "fataledatum": "$fataleDatum",
                    "medewerker": {
                        "username": "${BEHANDELAAR_1.username}",
                        "naam": "${BEHANDELAAR_1.displayName}"
                    },
                    "groep": {
                        "id": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "naam": "${GROUP_BEHANDELAARS_TEST_1.description}"
                    },
                    "taakdata": {
                        "emailadres": "$TEST_AANVULLENDE_INFORMATIE_EMAIL",
                        "body": "$TEST_AANVULLENDE_INFORMATIE_MAIL_BODY"
                    }
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        )

        val doHumanTaskPlanItemResponseBody = doHumanTaskPlanItemResponse.bodyAsString
        logger.info { "Start task response: $doHumanTaskPlanItemResponseBody" }
        doHumanTaskPlanItemResponse.code shouldBe HTTP_NO_CONTENT
        return zaakUuid to zaakIdentification
    }

    given("A caller without an API key") {
        `when`("the old signaleringen are deleted") {
            val response = itestHttpClient.performDeleteRequest(
                url = "$ZAC_API_URI/internal/signaleringen/delete-old",
                headers = Headers.headersOf("Content-Type", "application/json")
            )

            then("the request is refused") {
                response.code shouldBe HTTP_UNAUTHORIZED
            }
        }
    }

    given(
        """
            A user who has 'taak verlopen email notificaties' turned on 
            and a zaak with a task that is assigned and that has a fatal/due date within one day from the zaak start date,
            that was deleted in Open Zaak while its task is still open in ZAC,
            and a second such zaak that was created after it and still exists,
            and a behandelaar is logged in
            """
    ) {
        val response = itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/signaleringen/instellingen",
            headers = Headers.headersOf(
                "Content-Type",
                "application/json"
            ),
            requestBodyAsString = """{ "isMailEnabled": true, "subjecttype": "TAAK", "type": "TAAK_VERLOPEN" }""",
            testUser = BEHANDELAAR_1
        )
        response.code shouldBe HTTP_OK

        val (deletedZaakUuid, _) = createZaakWithOverdueTaskAssignedToBehandelaar()
        val (_, zaakIdentification) = createZaakWithOverdueTaskAssignedToBehandelaar()
        itestHttpClient.performZgwApiDeleteRequest(
            url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaken/$deletedZaakUuid"
        ).code shouldBe HTTP_NO_CONTENT

        `when`("The internal endpoint to send signaleringen is called with a valid API key") {
            val sendSignaleringenResponse = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/internal/signaleringen/send-signaleringen",
                headers = mapOf(
                    "Content-Type" to "application/json",
                    "X-API-KEY" to ZAC_INTERNAL_ENDPOINTS_API_KEY
                ).toHeaders()
            )

            then("the response should be 'ok' and the task signalering email of the zaak that exists should be sent") {
                sendSignaleringenResponse.code shouldBe HTTP_OK
                val sendSignaleringenResponseBody = sendSignaleringenResponse.bodyAsString
                logger.info { "Response: $sendSignaleringenResponseBody" }
                sendSignaleringenResponseBody shouldBe "Started sending signaleringen using job: 'Signaleringen verzenden'"

                // give it some time until the signaleringen mail has been sent by ZAC and received by Greenmail
                lateinit var receivedMails: JSONArray
                eventually(5.seconds) {
                    val receivedMailsResponse = itestHttpClient.performGetRequest(
                        url = "$GREENMAIL_API_URI/user/${BEHANDELAAR_1.email}/messages/",
                        testUser = BEHANDELAAR_1
                    )
                    receivedMailsResponse.code shouldBe HTTP_OK
                    receivedMails = JSONArray(receivedMailsResponse.bodyAsString)
                    receivedMails.length() shouldBe 1
                }
                with(JSONArray(receivedMails).getJSONObject(0)) {
                    getString("subject") shouldBe "Actie nodig, handel jouw taak voor zaak $zaakIdentification spoedig af"
                    with(getString("mimeMessage")) {
                        this shouldStartWith "Return-Path: <$TEST_GEMEENTE_EMAIL_ADDRESS>"
                        this shouldContain
                            "Voor zaak $zaakIdentification over $ZAAK_DESCRIPTION_1 staat een belangrijke een taak op jouw naam. " +
                            "De fatale datum voor het afhandelen is verstreken."
                    }
                }
            }
        }
    }
})
