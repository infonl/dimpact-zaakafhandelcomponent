/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldContainJsonKeyValue
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.nondeterministic.eventuallyConfig
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.date.shouldBeBetween
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.OpenZaakClient
import nl.info.zac.itest.client.TaskHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHANDELAAR_1_EN_BRP_ZOEKER_2
import nl.info.zac.itest.config.BEHANDELAAR_2
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration
import nl.info.zac.itest.config.ItestConfiguration.DATE_2024_01_31
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2024_01_31
import nl.info.zac.itest.config.ItestConfiguration.GREENMAIL_API_URI
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_URI
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_NAME_BEHANDELAAR
import nl.info.zac.itest.config.ItestConfiguration.START_DATE
import nl.info.zac.itest.config.ItestConfiguration.TEST_TXT_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.TEXT_MEDIA_TYPE
import nl.info.zac.itest.config.ItestConfiguration.VERTROUWELIJKHEIDAANDUIDING_OPENBAAR
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_OMSCHRIJVING
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.TestUser
import nl.info.zac.itest.util.ZAC_ZONE
import nl.info.zac.itest.util.nowInZac
import nl.info.zac.itest.util.todayInZac
import okhttp3.Headers
import okhttp3.Headers.Companion.toHeaders
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val ZAAK_OP_NAAM_OMSCHRIJVING = "fakeZaakOpNaamOmschrijving"
private const val ZAAK_DOCUMENT_TOEGEVOEGD_OMSCHRIJVING = "fakeZaakDocumentToegevoegdOmschrijving"

@Isolate
class SignaleringRestServiceTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val openZaakClient = OpenZaakClient(itestHttpClient)
    val afterThirtySeconds = eventuallyConfig {
        duration = 30.seconds
        interval = 500.milliseconds
    }
    lateinit var zaakUUID: UUID
    lateinit var zaakIdentificatie: String
    lateinit var zaakPath: String

    val taskHelper = TaskHelper(zacClient)
    val recipient = BEHANDELAAR_1_EN_BRP_ZOEKER_2

    fun readRecipientInstellingen(type: String) =
        itestHttpClient.performGetRequest(url = "$ZAC_API_URI/signaleringen/instellingen", testUser = recipient).run {
            code shouldBe HTTP_OK
            JSONArray(bodyAsString).let { instellingen ->
                (0 until instellingen.length())
                    .map(instellingen::getJSONObject)
                    .single { it.getString("type") == type }
            }
        }

    fun updateRecipientMail(type: String, isMailEnabled: Boolean) =
        itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/signaleringen/instellingen",
            headers = Headers.headersOf("Content-Type", "application/json"),
            requestBodyAsString = readRecipientInstellingen(type)
                .put("isMailEnabled", isMailEnabled)
                .put("isDashboardEnabled", false)
                .toString(),
            testUser = recipient
        )

    fun sendNotification(resource: String, zaakUuid: UUID, resourceUrl: String) =
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/notificaties",
            headers = Headers.headersOf(
                "Content-Type",
                "application/json",
                "Authorization",
                ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
            ),
            requestBodyAsString = JSONObject(
                mapOf(
                    "actie" to "create",
                    "kanaal" to "zaken",
                    "resource" to resource,
                    "hoofdObject" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
                    "resourceUrl" to resourceUrl.replace(OPEN_ZAAK_EXTERNAL_URI, OPEN_ZAAK_BASE_URI),
                    "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
                )
            ).toString()
        ).code shouldBe HTTP_NO_CONTENT

    suspend fun shouldHaveReceivedMail(subject: String, addressee: TestUser = recipient) =
        eventually(afterThirtySeconds) {
            val response = itestHttpClient.performGetRequest(url = "$GREENMAIL_API_URI/user/${addressee.email}/messages/")
            response.code shouldBe HTTP_OK
            JSONArray(response.bodyAsString).let { mails ->
                (0 until mails.length())
                    .map(mails::getJSONObject)
                    .filter { it.getString("subject") == subject }
            } shouldHaveSize 1
        }

    fun createZaakOfRecipient(description: String): UUID =
        zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            behandelaarId = recipient.username,
            behandelaarName = recipient.displayName,
            description = description,
            startDate = DATE_TIME_2000_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).getString("uuid").run(UUID::fromString)
        }

    given("A logged-in behandelaar") {
        `when`("dashboard signaleringen are turned on for all signalering types") {
            val notificationBodies = arrayOf(
                """{"isDashboardEnabled":true,"isMailEnabled":false,"subjecttype":"ZAAK","type":"ZAAK_DOCUMENT_TOEGEVOEGD"}""",
                """{"isDashboardEnabled":true,"isMailEnabled":false,"subjecttype":"ZAAK","type":"ZAAK_OP_NAAM"}""",
                """{"isDashboardEnabled":true,"isMailEnabled":false,"subjecttype":"ZAAK","type":"ZAAK_VERLOPEND"}""",
                """{"isDashboardEnabled":true,"isMailEnabled":false,"subjecttype":"TAAK","type":"TAAK_OP_NAAM"}"""
            )
            notificationBodies.forEach {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/signaleringen/instellingen",
                    headers = Headers.headersOf(
                        "Content-Type",
                        "application/json"
                    ),
                    requestBodyAsString = it,
                    testUser = BEHANDELAAR_1
                )

                then("the response should be 'ok'") {
                    response.code shouldBe HTTP_OK
                }
            }
        }

        `when`("the signalering types for which the dashboard is turned on are requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/signaleringen/typen/dashboard",
                testUser = BEHANDELAAR_1
            )

            then("all signalering types for which the dashboard was turned on are returned") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                with(JSONArray(responseBody)) {
                    (0 until length()).map(::getString) shouldContainExactlyInAnyOrder listOf(
                        "ZAAK_DOCUMENT_TOEGEVOEGD",
                        "ZAAK_OP_NAAM",
                        "ZAAK_VERLOPEND",
                        "TAAK_OP_NAAM"
                    )
                }
            }
        }
    }

    given("A logged-in behandelaar and a newly created zaak assigned to this user") {
        zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            behandelaarId = BEHANDELAAR_1.username,
            startDate = DATE_TIME_2024_01_31,
            testUser = BEHANDELAAR_1
        ).run {
            val responseBody = bodyAsString
            logger.info { "Response: $responseBody" }
            this.code shouldBe HTTP_OK
            JSONObject(responseBody).run {
                zaakUUID = getString("uuid").run(UUID::fromString)
                zaakIdentificatie = getString("identificatie")
            }
        }

        zaakPath = "zaken/api/v1/zaken/$zaakUUID"
        // retrieve the roles of this zaak from Open Zaak
        val zaakRollenResponse = openZaakClient.getRolesForZaak(zaakUUID)
        val responseBody = zaakRollenResponse.bodyAsString
        logger.info { "Response: $responseBody" }
        zaakRollenResponse.code shouldBe HTTP_OK
        val zaakRollen = JSONObject(responseBody).getJSONArray("results")
        val zaakRollenUrl = (0 until zaakRollen.length())
            .map(zaakRollen::getJSONObject)
            .single {
                it.getString("omschrijving") == ROLTYPE_NAME_BEHANDELAAR &&
                    it.getString("betrokkeneType") == "medewerker"
            }
            .getString("url")
            .replace(OPEN_ZAAK_EXTERNAL_URI, OPEN_ZAAK_BASE_URI)
        val now = ZonedDateTime.now(ZoneId.of("UTC"))

        `when`("a notification is sent to ZAC that a rol is updated") {
            val response = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/notificaties",
                headers = Headers.headersOf(
                    "Content-Type",
                    "application/json",
                    "Authorization",
                    ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
                ),
                requestBodyAsString = JSONObject(
                    mapOf(
                        "actie" to "create",
                        "kanaal" to "zaken",
                        "resource" to "rol",
                        "hoofdObject" to "$OPEN_ZAAK_BASE_URI/$zaakPath",
                        "resourceUrl" to zaakRollenUrl,
                        "aanmaakdatum" to now.plusSeconds(1).toString()
                    )
                ).toString()
            )

            then("the response should be 'no content'") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_NO_CONTENT
            }
        }

        `when`("a second notification is sent to ZAC that a rol is updated for the same zaak") {
            val response = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/notificaties",
                headers = Headers.headersOf(
                    "Content-Type",
                    "application/json",
                    "Authorization",
                    ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
                ),
                requestBodyAsString = JSONObject(
                    mapOf(
                        "actie" to "create",
                        "kanaal" to "zaken",
                        "resource" to "rol",
                        "hoofdObject" to "$OPEN_ZAAK_BASE_URI/$zaakPath",
                        "resourceUrl" to zaakRollenUrl,
                        "aanmaakdatum" to now.plusSeconds(2).toString()
                    )
                ).toString()
            )

            then("the response should be 'no content'") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_NO_CONTENT
            }
        }

        `when`("the latest signaleringen are requested") {
            then("it returns a date between the start of the tests and current moment") {
                // The backend event processing is asynchronous. Wait a bit until the events are processed
                eventually(afterThirtySeconds) {
                    val response = itestHttpClient.performGetRequest(
                        url = "$ZAC_API_URI/signaleringen/latest",
                        testUser = BEHANDELAAR_1,
                    )
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK

                    // application/json should be changed to text/plain in the endpoint to get rid of the quotes
                    val dateString = responseBody.replace("\"", "")

                    val date = ZonedDateTime.parse(dateString, DateTimeFormatter.ISO_DATE_TIME)
                        .withZoneSameInstant(ZAC_ZONE).toLocalDateTime()
                    date.shouldBeBetween(START_DATE, nowInZac().toLocalDateTime())
                }
            }
        }

        `when`("the list of zaken signaleringen for ZAAK_OP_NAAM is requested") {
            val response = itestHttpClient.performPutRequest(
                "$ZAC_API_URI/signaleringen/zaken/ZAAK_OP_NAAM",
                requestBodyAsString = """{
                        "page": 0,
                        "rows": 5,
                        "sortField": "SIGNALERING_TIJDSTIP",
                        "sortOrder": "DESC"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1,
            )
            val responseBody = response.bodyAsString
            logger.info { "Response: $responseBody" }
            response.code shouldBe HTTP_OK

            then("the returned list should contain one result, being the newly created zaak") {
                with(responseBody) {
                    shouldContainJsonKeyValue("totaal", 1)
                    with(JSONObject(responseBody).getJSONArray("resultaten").getJSONObject(0).toString()) {
                        shouldContainJsonKeyValue("identificatie", zaakIdentificatie)
                        shouldContainJsonKeyValue("startdatum", DATE_2024_01_31.toString())
                        shouldContainJsonKeyValue("omschrijving", ZAAK_OMSCHRIJVING)
                        shouldContainJsonKeyValue(
                            "zaaktype",
                            ZAAKTYPE_CMMN_TEST_2_DESCRIPTION
                        )
                    }
                }
            }
        }

        `when`("the list of zaken signaleringen is requested with wrong page") {
            val response = itestHttpClient.performPutRequest(
                "$ZAC_API_URI/signaleringen/zaken/ZAAK_OP_NAAM",
                requestBodyAsString = """
                    {
                        "page": 2,
                        "rows": 5,
                        "sortField": "SIGNALERING_TIJDSTIP",
                        "sortOrder": "DESC"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1,
            )
            val responseBody = response.bodyAsString
            logger.info { "Response: $responseBody" }

            then("400 should be returned") {
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody.shouldContainJsonKeyValue("message", "Requested page 2 must be <= 1")
            }
        }

        `when`(
            """
            the create enkelvoudig informatie object with file upload endpoint is called for the zaak with a TXT file
            """
        ) {
            val response = zacClient.createEnkelvoudigInformatieobjectForZaak(
                zaakUUID = zaakUUID,
                fileName = TEST_TXT_FILE_NAME,
                fileMediaType = TEXT_MEDIA_TYPE,
                vertrouwelijkheidaanduiding = VERTROUWELIJKHEIDAANDUIDING_OPENBAAR,
                testUser = BEHANDELAAR_1,
            )

            then("the response should be OK and contain information for the created document") {
                val responseBody = response.bodyAsString
                logger.info { "response: $responseBody" }
                response.code shouldBe HTTP_OK
            }
        }

        `when`("a notification is sent to ZAC that a document was added to the zaak") {
            // obtain the zaakinformatieobject URL from OpenZaak for the document that was just added to the zaak
            val zaakInformatieObjectenResponse = itestHttpClient.performZgwApiGetRequest(
                url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaakinformatieobjecten?zaak=$OPEN_ZAAK_EXTERNAL_URI/$zaakPath"
            )
            val responseBody = zaakInformatieObjectenResponse.bodyAsString
            logger.info { "Response: $responseBody" }
            val now = ZonedDateTime.now(ZoneId.of("UTC"))
            zaakInformatieObjectenResponse.code shouldBe HTTP_OK
            val zaakInformatieObjectenUrl = JSONArray(responseBody)
                .getJSONObject(0)
                .getString("url")
            logger.info { "Zaak informatie objecten URL: $zaakInformatieObjectenUrl" }
            val response = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/notificaties",
                headers = Headers.headersOf(
                    "Content-Type",
                    "application/json",
                    "Authorization",
                    ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
                ),
                requestBodyAsString = JSONObject(
                    mapOf(
                        "actie" to "create",
                        "kanaal" to "zaken",
                        "resource" to "zaakinformatieobject",
                        "hoofdObject" to "$OPEN_ZAAK_BASE_URI/$zaakPath",
                        "resourceUrl" to zaakInformatieObjectenUrl,
                        "aanmaakdatum" to now.toString()
                    )
                ).toString()
            )
            then("the response should be 'no content'") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_NO_CONTENT
            }
            and("the list of zaken signaleringen for ZAAK_DOCUMENT_TOEGEVOEGD is requested") {
                // it may take a while before the notification is processed and the signalering is created
                lateinit var responseBody: String
                eventually(10.seconds) {
                    val response = itestHttpClient.performPutRequest(
                        "$ZAC_API_URI/signaleringen/zaken/ZAAK_DOCUMENT_TOEGEVOEGD",
                        requestBodyAsString = """
                            {
                                "page": 0,
                                "rows": 5,
                                "sortField": "SIGNALERING_TIJDSTIP",
                                "sortOrder": "DESC"
                            }
                        """.trimIndent(),
                        testUser = BEHANDELAAR_1,
                    )
                    responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    JSONObject(responseBody).getDouble("totaal") shouldBe 1.0
                }

                then("a response of 1 is returned for the zaak to which a document was added") {
                    with(responseBody) {
                        shouldContainJsonKeyValue("totaal", 1)
                        with(JSONObject(responseBody).getJSONArray("resultaten").getJSONObject(0).toString()) {
                            shouldContainJsonKeyValue("identificatie", zaakIdentificatie)
                            shouldContainJsonKeyValue("startdatum", DATE_2024_01_31.toString())
                            shouldContainJsonKeyValue("omschrijving", ZAAK_OMSCHRIJVING)
                            shouldContainJsonKeyValue(
                                "zaaktype",
                                ZAAKTYPE_CMMN_TEST_2_DESCRIPTION
                            )
                        }
                    }
                }
            }
        }
    }

    given(
        """
        Two existing signaleringen and the ZAC environment variable 'SIGNALERINGEN_DELETE_OLDER_THAN_DAYS' set to 0 days
        """
    ) {
        `when`("the old signaleringen are deleted without an API key") {
            val response = itestHttpClient.performDeleteRequest(
                url = "$ZAC_API_URI/internal/signaleringen/delete-old",
                headers = Headers.headersOf("Content-Type", "application/json")
            )

            then("the request is refused") {
                response.code shouldBe HTTP_UNAUTHORIZED
            }
        }

        `when`("signaleringen older than 0 days are deleted") {
            // internal endpoint without user authorisation, but with API key in header
            val response = itestHttpClient.performDeleteRequest(
                url = "$ZAC_API_URI/internal/signaleringen/delete-old",
                headers = mapOf(
                    "Content-Type" to "application/json",
                    "X-API-KEY" to ItestConfiguration.ZAC_INTERNAL_ENDPOINTS_API_KEY
                ).toHeaders()
            )
            val responseBody = response.bodyAsString
            logger.info { "Response: $responseBody" }

            then("at least the two existing signaleringen should be deleted") {
                response.code shouldBe HTTP_OK

                with(JSONObject(responseBody)) {
                    // there may be more than two signaleringen deleted if other tests have created signaleringen as well
                    getInt("deletedSignaleringenCount") shouldBeGreaterThan 1
                }
            }
        }
    }

    given("A logged-in behandelaar who has not changed the taak afgerond signalering") {
        fun readTaakAfgerondInstellingen() =
            itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/signaleringen/instellingen",
                testUser = BEHANDELAAR_1
            ).run {
                code shouldBe HTTP_OK
                JSONArray(bodyAsString).let { instellingen ->
                    (0 until instellingen.length())
                        .map(instellingen::getJSONObject)
                        .single { it.getString("type") == "TAAK_AFGEROND" }
                }
            }

        fun updateTaakAfgerondMail(isMailEnabled: Boolean) =
            itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/signaleringen/instellingen",
                headers = Headers.headersOf("Content-Type", "application/json"),
                requestBodyAsString = """{"isMailEnabled":$isMailEnabled,"subjecttype":"TAAK","type":"TAAK_AFGEROND"}""",
                testUser = BEHANDELAAR_1
            )

        `when`("the signalering instellingen are requested") {
            val taakAfgerondInstellingen = readTaakAfgerondInstellingen()

            then("the taak afgerond signalering is mailed by default and has no dashboard option") {
                taakAfgerondInstellingen.getBoolean("isMailEnabled") shouldBe true
                taakAfgerondInstellingen.isNull("isDashboardEnabled") shouldBe true
            }
        }

        `when`("the mail of the taak afgerond signalering is turned off") {
            val response = updateTaakAfgerondMail(isMailEnabled = false)

            then("it stays off") {
                response.code shouldBe HTTP_OK
                readTaakAfgerondInstellingen().getBoolean("isMailEnabled") shouldBe false
            }
        }

        `when`("the mail of the taak afgerond signalering is turned on again") {
            val response = updateTaakAfgerondMail(isMailEnabled = true)

            then("it is on again") {
                response.code shouldBe HTTP_OK
                readTaakAfgerondInstellingen().getBoolean("isMailEnabled") shouldBe true
            }
        }
    }

    given("A logged-in beheerder and a group that has not changed its signalering instellingen") {
        val groupInstellingenUrl = "$ZAC_API_URI/signaleringen/group/${GROUP_BEHANDELAARS_TEST_1.name}/instellingen"

        fun readGroupInstellingen() =
            itestHttpClient.performGetRequest(url = groupInstellingenUrl, testUser = BEHEERDER_1).run {
                code shouldBe HTTP_OK
                JSONArray(bodyAsString).let { instellingen ->
                    (0 until instellingen.length()).map(instellingen::getJSONObject)
                }
            }

        fun updateGroupZaakOpNaamMail(isMailEnabled: Boolean) =
            itestHttpClient.performPutRequest(
                url = groupInstellingenUrl,
                headers = Headers.headersOf("Content-Type", "application/json"),
                requestBodyAsString = """{"isMailEnabled":$isMailEnabled,"subjecttype":"ZAAK","type":"ZAAK_OP_NAAM"}""",
                testUser = BEHEERDER_1
            )

        `when`("a behandelaar, who may not manage ZAC, requests the signalering instellingen of the group") {
            val response = itestHttpClient.performGetRequest(url = groupInstellingenUrl, testUser = BEHANDELAAR_1)

            then("the request is refused") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("a behandelaar, who may not manage ZAC, changes a signalering instelling of the group") {
            val response = itestHttpClient.performPutRequest(
                url = groupInstellingenUrl,
                headers = Headers.headersOf("Content-Type", "application/json"),
                requestBodyAsString = """{"isMailEnabled":true,"subjecttype":"ZAAK","type":"ZAAK_OP_NAAM"}""",
                testUser = BEHANDELAAR_1
            )

            then("the request is refused") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("the signalering instellingen of the group are requested") {
            val groupInstellingen = readGroupInstellingen()

            then("only the zaak op naam signalering is returned, not mailed and without a dashboard option") {
                with(groupInstellingen.single()) {
                    getString("type") shouldBe "ZAAK_OP_NAAM"
                    getBoolean("isMailEnabled") shouldBe false
                    isNull("isDashboardEnabled") shouldBe true
                }
            }
        }

        `when`("the mail of the zaak op naam signalering of the group is turned on") {
            val response = updateGroupZaakOpNaamMail(isMailEnabled = true)

            then("it stays on") {
                response.code shouldBe HTTP_OK
                readGroupInstellingen().single().getBoolean("isMailEnabled") shouldBe true
            }
        }

        `when`("the mail of the zaak op naam signalering of the group is turned off again") {
            val response = updateGroupZaakOpNaamMail(isMailEnabled = false)

            then("it is off again") {
                response.code shouldBe HTTP_OK
                readGroupInstellingen().single().getBoolean("isMailEnabled") shouldBe false
            }
        }
    }

    given("A behandelaar who has the mail of the zaak op naam signalering turned on") {
        updateRecipientMail(type = "ZAAK_OP_NAAM", isMailEnabled = true).code shouldBe HTTP_OK

        `when`("ZAC is notified that this behandelaar became the behandelaar of a zaak") {
            val zaakUuid = createZaakOfRecipient(description = ZAAK_OP_NAAM_OMSCHRIJVING)
            val behandelaarRolUrl = JSONObject(openZaakClient.getRolesForZaak(zaakUuid).bodyAsString)
                .getJSONArray("results")
                .let { rollen -> (0 until rollen.length()).map(rollen::getJSONObject) }
                .single {
                    it.getString("omschrijving") == ROLTYPE_NAME_BEHANDELAAR &&
                        it.getString("betrokkeneType") == "medewerker"
                }
                .getString("url")
            sendNotification(resource = "rol", zaakUuid = zaakUuid, resourceUrl = behandelaarRolUrl)

            then("the behandelaar is mailed that the zaak is on their name") {
                shouldHaveReceivedMail("Nieuwe zaak op jouw naam met omschrijving: $ZAAK_OP_NAAM_OMSCHRIJVING")
            }
        }

        `when`("the mail of the zaak op naam signalering is turned off again") {
            val response = updateRecipientMail(type = "ZAAK_OP_NAAM", isMailEnabled = false)

            then("it is off again") {
                response.code shouldBe HTTP_OK
                readRecipientInstellingen("ZAAK_OP_NAAM").getBoolean("isMailEnabled") shouldBe false
            }
        }
    }

    given("A zaakbehandelaar who has the mail of the zaak document toegevoegd signalering turned on") {
        updateRecipientMail(type = "ZAAK_DOCUMENT_TOEGEVOEGD", isMailEnabled = true).code shouldBe HTTP_OK
        val zaakUuid = createZaakOfRecipient(description = ZAAK_DOCUMENT_TOEGEVOEGD_OMSCHRIJVING)

        `when`("another behandelaar adds a document to the zaak and ZAC is notified of it") {
            zacClient.createEnkelvoudigInformatieobjectForZaak(
                zaakUUID = zaakUuid,
                fileName = TEST_TXT_FILE_NAME,
                fileMediaType = TEXT_MEDIA_TYPE,
                vertrouwelijkheidaanduiding = VERTROUWELIJKHEIDAANDUIDING_OPENBAAR,
                testUser = BEHANDELAAR_1
            ).code shouldBe HTTP_OK
            val zaakInformatieobjectUrl = itestHttpClient.performZgwApiGetRequest(
                url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaakinformatieobjecten" +
                    "?zaak=$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaken/$zaakUuid"
            ).run {
                code shouldBe HTTP_OK
                JSONArray(bodyAsString).getJSONObject(0).getString("url")
            }
            sendNotification(resource = "zaakinformatieobject", zaakUuid = zaakUuid, resourceUrl = zaakInformatieobjectUrl)

            then("the zaakbehandelaar is mailed that a document was added to the zaak") {
                shouldHaveReceivedMail("Nieuw document aan zaak ‘$ZAAK_DOCUMENT_TOEGEVOEGD_OMSCHRIJVING’ toegevoegd")
            }
        }

        `when`("the mail of the zaak document toegevoegd signalering is turned off again") {
            val response = updateRecipientMail(type = "ZAAK_DOCUMENT_TOEGEVOEGD", isMailEnabled = false)

            then("it is off again") {
                response.code shouldBe HTTP_OK
                readRecipientInstellingen("ZAAK_DOCUMENT_TOEGEVOEGD").getBoolean("isMailEnabled") shouldBe false
            }
        }
    }

    given("A behandelaar who has the mail of the taak op naam signalering turned on and a zaak with an unassigned task") {
        updateRecipientMail(type = "TAAK_OP_NAAM", isMailEnabled = true).code shouldBe HTTP_OK
        lateinit var zaakUuid: UUID
        lateinit var zaakIdentificatie: String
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
            }
        }
        val taskId = taskHelper.startAanvullendeInformatieTaskForZaak(
            zaakUuid = zaakUuid,
            zaakIdentificatie = zaakIdentificatie,
            fatalDate = todayInZac().plusWeeks(1),
            group = GROUP_BEHANDELAARS_TEST_1,
            testUser = BEHANDELAAR_1
        )

        `when`("another behandelaar assigns the task to this behandelaar") {
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/taken/toekennen",
                requestBodyAsString = """
                    {
                        "taakId": "$taskId",
                        "zaakUuid": "$zaakUuid",
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "behandelaarId": "${recipient.username}",
                        "reden": "fakeReason"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )

            then("the behandelaar is mailed that the task is on their name") {
                response.code shouldBe HTTP_NO_CONTENT
                shouldHaveReceivedMail("Nieuwe taak op jouw naam voor een $ZAAKTYPE_CMMN_TEST_2_DESCRIPTION-zaak")
            }
        }

        `when`("the mail of the taak op naam signalering is turned off again") {
            val response = updateRecipientMail(type = "TAAK_OP_NAAM", isMailEnabled = false)

            then("it is off again") {
                response.code shouldBe HTTP_OK
                readRecipientInstellingen("TAAK_OP_NAAM").getBoolean("isMailEnabled") shouldBe false
            }
        }
    }

    given("Two behandelaars with the taak op naam signalering on their dashboard and a zaak with an unassigned task") {
        val behandelaarWithoutReadRight = BEHANDELAAR_2

        fun updateTaakOpNaamInstellingen(testUser: TestUser, isDashboardEnabled: Boolean, isMailEnabled: Boolean) =
            itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/signaleringen/instellingen",
                headers = Headers.headersOf("Content-Type", "application/json"),
                requestBodyAsString = JSONObject(
                    mapOf(
                        "isDashboardEnabled" to isDashboardEnabled,
                        "isMailEnabled" to isMailEnabled,
                        "subjecttype" to "TAAK",
                        "type" to "TAAK_OP_NAAM"
                    )
                ).toString(),
                testUser = testUser
            ).code shouldBe HTTP_OK

        fun listTaakOpNaamSignaleringTaskIds(testUser: TestUser) =
            itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/signaleringen/taken/TAAK_OP_NAAM",
                testUser = testUser
            ).run {
                logger.info { "Response: $bodyAsString" }
                code shouldBe HTTP_OK
                JSONArray(bodyAsString).let { taken ->
                    (0 until taken.length()).map { taken.getJSONObject(it).getString("id") }
                }
            }

        updateTaakOpNaamInstellingen(recipient, isDashboardEnabled = true, isMailEnabled = false)
        updateTaakOpNaamInstellingen(behandelaarWithoutReadRight, isDashboardEnabled = true, isMailEnabled = true)
        lateinit var zaakUuid: UUID
        lateinit var zaakIdentificatie: String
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
            }
        }
        val taskId = taskHelper.startAanvullendeInformatieTaskForZaak(
            zaakUuid = zaakUuid,
            zaakIdentificatie = zaakIdentificatie,
            fatalDate = todayInZac().plusWeeks(1),
            group = GROUP_BEHANDELAARS_TEST_1,
            testUser = BEHANDELAAR_1
        )

        fun assignTaskTo(assignee: TestUser) =
            itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/taken/toekennen",
                requestBodyAsString = """
                    {
                        "taakId": "$taskId",
                        "zaakUuid": "$zaakUuid",
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "behandelaarId": "${assignee.username}",
                        "reden": "fakeReason"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            ).code shouldBe HTTP_NO_CONTENT

        `when`("the task is assigned to a behandelaar who may read it") {
            assignTaskTo(recipient)

            then("the task is listed in the taak op naam signaleringen of that behandelaar") {
                eventually(afterThirtySeconds) {
                    listTaakOpNaamSignaleringTaskIds(recipient) shouldContain taskId
                }
            }
        }

        `when`("the task is assigned to a behandelaar who may not read it") {
            assignTaskTo(behandelaarWithoutReadRight)
            shouldHaveReceivedMail(
                subject = "Nieuwe taak op jouw naam voor een $ZAAKTYPE_CMMN_TEST_2_DESCRIPTION-zaak",
                addressee = behandelaarWithoutReadRight
            )

            then("the task is not listed in the taak op naam signaleringen of that behandelaar") {
                listTaakOpNaamSignaleringTaskIds(behandelaarWithoutReadRight) shouldNotContain taskId
            }
        }

        `when`("the taak op naam signalering is turned off again") {
            then("both behandelaars have it off") {
                updateTaakOpNaamInstellingen(recipient, isDashboardEnabled = false, isMailEnabled = false)
                updateTaakOpNaamInstellingen(
                    behandelaarWithoutReadRight,
                    isDashboardEnabled = false,
                    isMailEnabled = false
                )
            }
        }
    }
})
