/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.DocumentHelper
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2024_01_01
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_URI
import nl.info.zac.itest.config.ItestConfiguration.TEST_TXT_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.TEXT_MEDIA_TYPE
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import okhttp3.Headers
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

private const val DOCUMENT_TITLE = "fakeDocumentDetachedInOpenZaak"

class NotificationZaakinformatieobjectDestroyTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val documentHelper = DocumentHelper(zacClient)

    fun countIndexedDocuments() = itestHttpClient.performPutRequest(
        url = "$ZAC_API_URI/zoeken/list",
        requestBodyAsString = """
            {
                "alleenMijnZaken": false,
                "alleenOpenstaandeZaken": false,
                "alleenAfgeslotenZaken": false,
                "alleenMijnTaken": false,
                "zoeken": { "DOCUMENT_TITEL": "$DOCUMENT_TITLE" },
                "filters": {},
                "datums": {},
                "rows": 1,
                "page": 0,
                "type": "DOCUMENT"
            }
        """.trimIndent(),
        testUser = BEHANDELAAR_1
    ).run {
        code shouldBe HTTP_OK
        JSONObject(bodyAsString).getInt("totaal")
    }

    given("A document of a zaak that is in the search index") {
        val zaakUuid = zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2024_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            UUID.fromString(JSONObject(bodyAsString).getString("uuid"))
        }
        documentHelper.uploadDocumentToZaak(
            zaakUuid = zaakUuid,
            fileName = TEST_TXT_FILE_NAME,
            documentTitle = DOCUMENT_TITLE,
            authorName = BEHANDELAAR_1.displayName,
            mediaType = TEXT_MEDIA_TYPE,
            indexDocument = true,
            testUser = BEHANDELAAR_1
        )
        val zaakinformatieobjectUrl = itestHttpClient.performZgwApiGetRequest(
            url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaakinformatieobjecten" +
                "?zaak=$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaken/$zaakUuid"
        ).run {
            code shouldBe HTTP_OK
            JSONArray(bodyAsString).getJSONObject(0).getString("url")
        }

        `when`("the document is detached from the zaak in Open Zaak, and ZAC is notified of it") {
            itestHttpClient.performZgwApiDeleteRequest(url = zaakinformatieobjectUrl).code shouldBe HTTP_NO_CONTENT
            itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/notificaties",
                headers = Headers.headersOf(
                    "Content-Type",
                    "application/json",
                    "Authorization",
                    OPEN_NOTIFICATIONS_API_SECRET_KEY
                ),
                requestBodyAsString = JSONObject(
                    mapOf(
                        "kanaal" to "zaken",
                        "resource" to "zaakinformatieobject",
                        "hoofdObject" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
                        "resourceUrl" to zaakinformatieobjectUrl.replace(OPEN_ZAAK_EXTERNAL_URI, OPEN_ZAAK_BASE_URI),
                        "actie" to "destroy",
                        "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
                    )
                ).toString()
            ).code shouldBe HTTP_NO_CONTENT

            then("the document is no longer found as a document of a zaak, because it is no longer linked to one") {
                eventually(10.seconds) {
                    countIndexedDocuments() shouldBe 0
                }
            }
        }
    }
})
