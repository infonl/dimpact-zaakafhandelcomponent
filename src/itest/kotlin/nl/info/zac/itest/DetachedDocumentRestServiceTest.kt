/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldContainJsonKeyValue
import io.kotest.assertions.nondeterministic.continually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.DocumentHelper
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZaakHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.ItestConfiguration.FAKE_AUTHOR_NAME
import nl.info.zac.itest.config.ItestConfiguration.PDF_MEDIA_TYPE
import nl.info.zac.itest.config.ItestConfiguration.TEST_PDF_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RECORDMANAGER_1
import nl.info.zac.itest.config.TestUser
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

class DetachedDocumentRestServiceTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val zaakHelper = ZaakHelper(zacClient)
    val documentHelper = DocumentHelper(zacClient)

    suspend fun detachNewDocument(zaakUuid: UUID, title: String, reason: String, detachingUser: TestUser): UUID {
        val (documentUuid, _) = documentHelper.uploadDocumentToZaak(
            zaakUuid = zaakUuid,
            fileName = TEST_PDF_FILE_NAME,
            documentTitle = title,
            authorName = FAKE_AUTHOR_NAME,
            mediaType = PDF_MEDIA_TYPE,
            testUser = BEHANDELAAR_1
        )
        itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/zaken/zaakinformatieobjecten/ontkoppel",
            requestBodyAsString = JSONObject(
                mapOf(
                    "zaakUUID" to zaakUuid.toString(),
                    "documentUUID" to documentUuid.toString(),
                    "reden" to reason
                )
            ).toString(),
            testUser = detachingUser
        ).code shouldBe HTTP_NO_CONTENT
        return documentUuid
    }

    fun listDetachedDocumentUuids(filters: Map<String, Any>): List<UUID> {
        val response = itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/ontkoppeldedocumenten",
            requestBodyAsString = JSONObject(
                mapOf("page" to 0, "maxResults" to 100, "sort" to "", "order" to "") + filters
            ).toString(),
            testUser = COORDINATOR_1
        )
        response.code shouldBe HTTP_OK
        val resultaten = JSONObject(response.bodyAsString).getJSONArray("resultaten")
        return (0 until resultaten.length())
            .map { resultaten.getJSONObject(it).getString("documentUUID").let(UUID::fromString) }
    }

    given("A document that was detached from its zaak before ZAC handles its create notification") {
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val uniqueTitle = "Late notification itest ${UUID.randomUUID()}"
        val documentUuid = detachNewDocument(
            zaakUuid = zaakUuid,
            title = uniqueTitle,
            reason = "Reden late notificatie",
            detachingUser = BEHANDELAAR_1
        )

        `when`("the late create notification of the document reaches ZAC") {
            documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(documentUuid)

            then("the document stays an ontkoppeld document and does not also appear in the inbox") {
                continually(5.seconds) {
                    val inboxResponse = itestHttpClient.performPutRequest(
                        url = "$ZAC_API_URI/inboxdocumenten",
                        requestBodyAsString = JSONObject(
                            mapOf("page" to 0, "maxResults" to 10, "titel" to uniqueTitle)
                        ).toString(),
                        testUser = COORDINATOR_1
                    )
                    inboxResponse.code shouldBe HTTP_OK
                    JSONObject(inboxResponse.bodyAsString).getInt("totaal") shouldBe 0
                }
                listDetachedDocumentUuids(mapOf("titel" to uniqueTitle)) shouldBe listOf(documentUuid)
            }
        }
    }

    given("Two documents with their own titel and reden, detached one after the other by two users") {
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val uniqueToken = UUID.randomUUID().toString()
        val firstDocumentUuid = detachNewDocument(
            zaakUuid = zaakUuid,
            title = "Filter Itest $uniqueToken Eerste",
            reason = "Reden Eerste $uniqueToken",
            detachingUser = BEHANDELAAR_1
        )
        val secondDocumentUuid = detachNewDocument(
            zaakUuid = zaakUuid,
            title = "Filter Itest $uniqueToken Tweede",
            reason = "Reden Tweede $uniqueToken",
            detachingUser = COORDINATOR_1
        )
        val titleFilter = "titel" to "FILTER itest $uniqueToken"

        `when`("the list is filtered on part of the titel in another case and sorted on ontkoppeldOp ascending") {
            val documentUuids = listDetachedDocumentUuids(
                mapOf(titleFilter, "sort" to "ontkoppeldOp", "order" to "asc")
            )

            then("both documents are listed, the first detached one first") {
                documentUuids shouldBe listOf(firstDocumentUuid, secondDocumentUuid)
            }
        }

        `when`("the list is sorted on ontkoppeldOp descending") {
            val documentUuids = listDetachedDocumentUuids(
                mapOf(titleFilter, "sort" to "ontkoppeldOp", "order" to "desc")
            )

            then("the last detached document is listed first") {
                documentUuids shouldBe listOf(secondDocumentUuid, firstDocumentUuid)
            }
        }

        `when`("the list is filtered on part of the reden in another case") {
            val documentUuids = listDetachedDocumentUuids(mapOf("reden" to "REDEN tweede $uniqueToken"))

            then("only the document with that reden is listed") {
                documentUuids shouldBe listOf(secondDocumentUuid)
            }
        }

        `when`("the list is filtered on the user who detached the document") {
            val documentUuids = listDetachedDocumentUuids(
                mapOf(
                    titleFilter,
                    "ontkoppeldDoor" to JSONObject(
                        mapOf("username" to COORDINATOR_1.username, "naam" to COORDINATOR_1.displayName)
                    )
                )
            )

            then("only the document that this user detached is listed") {
                documentUuids shouldBe listOf(secondDocumentUuid)
            }
        }
    }

    given("A zaak exists with a document attached to it") {
        val (zaakIdentificatie, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val documentTitle = "detachedDocumentItestTitle-${System.currentTimeMillis()}"
        val (documentUuid, _) = documentHelper.uploadDocumentToZaak(
            zaakUuid = zaakUuid,
            fileName = TEST_PDF_FILE_NAME,
            documentTitle = documentTitle,
            authorName = FAKE_AUTHOR_NAME,
            mediaType = PDF_MEDIA_TYPE,
            testUser = BEHANDELAAR_1
        )
        val detachReason = "fakeDetachReason"

        `when`("the detach document endpoint is called to unlink the document from the zaak") {
            val detachResponse = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zaken/zaakinformatieobjecten/ontkoppel",
                requestBodyAsString = JSONObject(
                    mapOf(
                        "zaakUUID" to zaakUuid.toString(),
                        "documentUUID" to documentUuid.toString(),
                        "reden" to detachReason
                    )
                ).toString(),
                testUser = BEHANDELAAR_1
            )
            logger.info { "Detach response: ${detachResponse.bodyAsString}" }

            then("the response should be successful (no content)") {
                detachResponse.code shouldBe HTTP_NO_CONTENT
            }

            and("the list detached documents endpoint is called by a coordinator") {
                val listResponse = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/ontkoppeldedocumenten",
                    requestBodyAsString = """
                        {
                            "page": 0,
                            "maxResults": 25,
                            "sort": "",
                            "order": ""
                        }
                    """.trimIndent(),
                    testUser = COORDINATOR_1
                )
                val listResponseBody = listResponse.bodyAsString
                logger.info { "List detached documents response: $listResponseBody" }
                val responseJson = JSONObject(listResponseBody)
                val resultaten = responseJson.getJSONArray("resultaten")
                val detachedDoc = (0 until resultaten.length())
                    .map { resultaten.getJSONObject(it) }
                    .firstOrNull { it.getString("documentUUID") == documentUuid.toString() }
                val detachedDocumentId = detachedDoc?.getLong("id")

                then("the response should contain the detached document with the correct fields") {
                    listResponse.code shouldBe HTTP_OK
                    responseJson.getInt("totaal") shouldBeGreaterThanOrEqual 1
                    detachedDoc.shouldNotBeNull()
                    with(detachedDoc.toString()) {
                        shouldContainJsonKeyValue("zaakID", zaakIdentificatie)
                        shouldContainJsonKeyValue("reden", detachReason)
                    }
                }

                and(
                    "the delete detached document endpoint is called by a recordmanager with the id of the detached document"
                ) {
                    val deleteResponse = itestHttpClient.performDeleteRequest(
                        url = "$ZAC_API_URI/ontkoppeldedocumenten/$detachedDocumentId",
                        testUser = RECORDMANAGER_1
                    )
                    logger.info { "Delete response: ${deleteResponse.bodyAsString}" }

                    then("the response should be successful (no content)") {
                        deleteResponse.code shouldBe HTTP_NO_CONTENT
                    }

                    and("the list detached documents endpoint is called again by a coordinator") {
                        val listAfterDeleteResponse = itestHttpClient.performPutRequest(
                            url = "$ZAC_API_URI/ontkoppeldedocumenten",
                            requestBodyAsString = """
                                {
                                    "page": 0,
                                    "maxResults": 25,
                                    "sort": "",
                                    "order": ""
                                }
                            """.trimIndent(),
                            testUser = COORDINATOR_1
                        )
                        val listAfterDeleteBody = listAfterDeleteResponse.bodyAsString
                        logger.info { "List after delete response: $listAfterDeleteBody" }
                        val resultatenAfterDelete = JSONObject(listAfterDeleteBody).getJSONArray("resultaten")

                        then("the previously detached document should no longer be present") {
                            listAfterDeleteResponse.code shouldBe HTTP_OK
                            val isStillPresent = (0 until resultatenAfterDelete.length())
                                .map { resultatenAfterDelete.getJSONObject(it) }
                                .any { it.getString("documentUUID") == documentUuid.toString() }
                            isStillPresent shouldBe false
                        }
                    }

                    and(
                        "the get enkelvoudig informatie object endpoint is called for the deleted document"
                    ) {
                        val getResponse = itestHttpClient.performGetRequest(
                            url = "$ZAC_API_URI/informatieobjecten/informatieobject/$documentUuid/",
                            testUser = RECORDMANAGER_1
                        )
                        then(
                            "the response should be not found confirming the enkelvoudiginformatieobject was also deleted from Open Zaak"
                        ) {
                            logger.info { "Get enkelvoudiginformatieobject after delete response: ${getResponse.bodyAsString}" }
                            getResponse.code shouldBe HTTP_NOT_FOUND
                        }
                    }
                }
            }
        }
    }
})
