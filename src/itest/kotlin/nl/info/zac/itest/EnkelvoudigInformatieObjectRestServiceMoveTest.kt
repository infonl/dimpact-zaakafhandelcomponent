/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.DocumentHelper
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.OpenZaakClient
import nl.info.zac.itest.client.ZaakHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.ItestConfiguration.FAKE_AUTHOR_NAME
import nl.info.zac.itest.config.ItestConfiguration.PDF_MEDIA_TYPE
import nl.info.zac.itest.config.ItestConfiguration.TEST_PDF_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.config.TestUser
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

class EnkelvoudigInformatieObjectRestServiceMoveTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val openZaakClient = OpenZaakClient(itestHttpClient)
    val zaakHelper = ZaakHelper(zacClient)
    val documentHelper = DocumentHelper(zacClient)

    fun listWorklistDocumentUuids(worklist: String, uuidField: String, title: String): List<UUID> {
        val response = itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/$worklist",
            requestBodyAsString = JSONObject(
                mapOf("page" to 0, "maxResults" to 10, "sort" to "", "order" to "", "titel" to title)
            ).toString(),
            testUser = COORDINATOR_1
        )
        response.code shouldBe HTTP_OK
        val resultaten = JSONObject(response.bodyAsString).getJSONArray("resultaten")
        return (0 until resultaten.length())
            .map { resultaten.getJSONObject(it).getString(uuidField).let(UUID::fromString) }
    }

    fun listDetachedDocumentUuids(title: String) =
        listWorklistDocumentUuids("ontkoppeldedocumenten", "documentUUID", title)

    fun listInboxDocumentUuids(title: String) =
        listWorklistDocumentUuids("inboxdocumenten", "enkelvoudiginformatieobjectUUID", title)

    fun listZaakDocumentUuids(zaakUuid: UUID): List<UUID> {
        val response = itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/informatieobjecten/informatieobjectenList",
            requestBodyAsString = JSONObject(mapOf("zaakUUID" to zaakUuid.toString())).toString(),
            testUser = BEHANDELAAR_1
        )
        response.code shouldBe HTTP_OK
        val documents = JSONArray(response.bodyAsString)
        return (0 until documents.length())
            .map { documents.getJSONObject(it).getString("uuid").let(UUID::fromString) }
    }

    fun moveDocument(documentUuid: UUID, source: String, zaakIdentificatie: String, testUser: TestUser) =
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/informatieobjecten/informatieobject/verplaats",
            requestBodyAsString = JSONObject(
                mapOf(
                    "documentUUID" to documentUuid.toString(),
                    "bron" to source,
                    "nieuweZaakID" to zaakIdentificatie
                )
            ).toString(),
            testUser = testUser
        )

    given("A detached document, an inbox document and a zaak to move them to") {
        val (_, sourceZaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val (targetZaakIdentificatie, targetZaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val detachedTitle = "move-detached-itest-${UUID.randomUUID()}"
        val (detachedDocumentUuid, _) = documentHelper.uploadDocumentToZaak(
            zaakUuid = sourceZaakUuid,
            fileName = TEST_PDF_FILE_NAME,
            documentTitle = detachedTitle,
            authorName = FAKE_AUTHOR_NAME,
            mediaType = PDF_MEDIA_TYPE,
            testUser = BEHANDELAAR_1
        )
        itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/zaken/zaakinformatieobjecten/ontkoppel",
            requestBodyAsString = JSONObject(
                mapOf(
                    "zaakUUID" to sourceZaakUuid.toString(),
                    "documentUUID" to detachedDocumentUuid.toString(),
                    "reden" to "fakeDetachReason"
                )
            ).toString(),
            testUser = BEHANDELAAR_1
        ).code shouldBe HTTP_NO_CONTENT
        val inboxTitle = "move-inbox-itest-${UUID.randomUUID()}"
        val inboxDocumentUuid = openZaakClient.createEnkelvoudigInformatieobject(
            fileName = TEST_PDF_FILE_NAME,
            title = inboxTitle
        ).let {
            it.code shouldBe HTTP_CREATED
            JSONObject(it.bodyAsString).getString("url").substringAfterLast("/").let(UUID::fromString)
        }
        documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(inboxDocumentUuid)
        eventually(10.seconds) {
            listInboxDocumentUuids(inboxTitle) shouldBe listOf(inboxDocumentUuid)
        }

        `when`("a raadpleger, who may not move documents, moves the detached document to the zaak") {
            val response = moveDocument(
                documentUuid = detachedDocumentUuid,
                source = "ontkoppelde-documenten",
                zaakIdentificatie = targetZaakIdentificatie,
                testUser = RAADPLEGER_1
            )

            then("the request is forbidden and the document stays detached") {
                response.code shouldBe HTTP_FORBIDDEN
                listDetachedDocumentUuids(detachedTitle) shouldBe listOf(detachedDocumentUuid)
                listZaakDocumentUuids(targetZaakUuid) shouldNotContain detachedDocumentUuid
            }
        }

        `when`("a coordinator moves the detached document to the zaak") {
            val response = moveDocument(
                documentUuid = detachedDocumentUuid,
                source = "ontkoppelde-documenten",
                zaakIdentificatie = targetZaakIdentificatie,
                testUser = COORDINATOR_1
            )

            then("the zaak lists the document and the detached documents no longer do") {
                response.code shouldBe HTTP_NO_CONTENT
                listZaakDocumentUuids(targetZaakUuid) shouldContain detachedDocumentUuid
                listZaakDocumentUuids(sourceZaakUuid) shouldNotContain detachedDocumentUuid
                listDetachedDocumentUuids(detachedTitle) shouldBe emptyList()
            }
        }

        `when`("a coordinator moves the inbox document to the zaak") {
            val response = moveDocument(
                documentUuid = inboxDocumentUuid,
                source = "inbox-documenten",
                zaakIdentificatie = targetZaakIdentificatie,
                testUser = COORDINATOR_1
            )

            then("the zaak lists the document and the inbox documents no longer do") {
                response.code shouldBe HTTP_NO_CONTENT
                listZaakDocumentUuids(targetZaakUuid) shouldContain inboxDocumentUuid
                listInboxDocumentUuids(inboxTitle) shouldBe emptyList()
            }
        }
    }
})
