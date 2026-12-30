/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.DocumentHelper
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZaakHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.ItestConfiguration.FAKE_AUTHOR_NAME
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_URI
import nl.info.zac.itest.config.ItestConfiguration.PDF_MEDIA_TYPE
import nl.info.zac.itest.config.ItestConfiguration.TEST_PDF_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RECORDMANAGER_1
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_OK
import java.util.UUID

class DetachedDocumentRestServiceBulkTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val zaakHelper = ZaakHelper(zacClient)
    val documentHelper = DocumentHelper(zacClient)
    val unknownDetachedDocumentId = 987_654_321L

    suspend fun detachNewDocument(zaakUuid: UUID, titlePrefix: String): UUID {
        val (documentUuid, _) = documentHelper.uploadDocumentToZaak(
            zaakUuid = zaakUuid,
            fileName = TEST_PDF_FILE_NAME,
            documentTitle = "$titlePrefix-${System.currentTimeMillis()}",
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
                    "reden" to "fakeBulkDetachReason"
                )
            ).toString(),
            testUser = BEHANDELAAR_1
        )
        return documentUuid
    }

    fun findDetachedDocumentId(documentUuid: UUID): Long {
        val listResponse = itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/ontkoppeldedocumenten",
            requestBodyAsString = """{"page": 0, "maxResults": 100, "sort": null, "order": null}""",
            testUser = COORDINATOR_1
        )
        val resultaten = JSONObject(listResponse.bodyAsString).getJSONArray("resultaten")
        return (0 until resultaten.length())
            .map(resultaten::getJSONObject)
            .first { it.getString("documentUUID") == documentUuid.toString() }
            .getLong("id")
    }

    fun JSONArray.toLongList() = (0 until length()).map(::getLong)

    given("Two detached documents and an id that does not exist") {
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val firstId = findDetachedDocumentId(detachNewDocument(zaakUuid, "bulkDeleteItest1"))
        val secondId = findDetachedDocumentId(detachNewDocument(zaakUuid, "bulkDeleteItest2"))

        `when`("the bulk delete endpoint is called by a recordmanager with the three ids") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten/lijst/verwijderen",
                requestBodyAsString = JSONObject(
                    mapOf("ids" to listOf(firstId, unknownDetachedDocumentId, secondId))
                ).toString(),
                testUser = RECORDMANAGER_1
            )

            then("the two documents are processed and the unknown id is reported as failed") {
                response.code shouldBe HTTP_OK
                val responseJson = JSONObject(response.bodyAsString)
                responseJson.getJSONArray("verwerkt").toLongList() shouldBe listOf(firstId, secondId)
                val failure = responseJson.getJSONArray("mislukt").getJSONObject(0)
                failure.getLong("id") shouldBe unknownDetachedDocumentId
                failure.getString("foutcode") shouldBe "NIET_GEVONDEN"
            }
        }

        `when`("the bulk delete endpoint is called with 101 ids") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten/lijst/verwijderen",
                requestBodyAsString = JSONObject(mapOf("ids" to (1L..101L).toList())).toString(),
                testUser = RECORDMANAGER_1
            )

            then("the request is refused") {
                response.code shouldBe HTTP_BAD_REQUEST
            }
        }
    }

    given("A detached document") {
        val (zaakIdentificatie, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val documentUuid = detachNewDocument(zaakUuid, "bulkInvalidItest")
        val id = findDetachedDocumentId(documentUuid)

        listOf(
            "an id that is not a whole number" to """{"ids":[$id.5]}""",
            "an id beyond the range of a Long" to """{"ids":[18446744073709551619]}""",
            "a body that is not JSON" to "fakeNotJson",
            "an empty body" to ""
        ).forEach { (description, requestBody) ->
            `when`("the bulk delete endpoint is called with $description") {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/ontkoppeldedocumenten/lijst/verwijderen",
                    requestBodyAsString = requestBody,
                    testUser = RECORDMANAGER_1
                )

                then("the request is refused and the document still exists") {
                    response.code shouldBe HTTP_BAD_REQUEST
                    findDetachedDocumentId(documentUuid) shouldBe id
                }
            }
        }

        `when`("the list is read") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten",
                requestBodyAsString = """{"page": 0, "maxResults": 100, "sort": null, "order": null}""",
                testUser = COORDINATOR_1
            )

            then("the document has the lock field that the frontend reads") {
                val resultaten = JSONObject(response.bodyAsString).getJSONArray("resultaten")
                (0 until resultaten.length())
                    .map(resultaten::getJSONObject)
                    .first { it.getLong("id") == id }
                    .getBoolean("isVergrendeld") shouldBe false
            }
        }

        `when`("a behandelaar, who lacks the inbox right, reads the list") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten",
                requestBodyAsString = """{"page": 0, "maxResults": 100, "sort": null, "order": null}""",
                testUser = BEHANDELAAR_1
            )

            then("the request is forbidden") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("a behandelaar, who lacks the inbox right, calls the bulk link endpoint") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten/lijst/koppelen",
                requestBodyAsString = JSONObject(
                    mapOf("ids" to listOf(id), "nieuweZaakID" to zaakIdentificatie)
                ).toString(),
                testUser = BEHANDELAAR_1
            )

            then("the request is forbidden and the document stays detached") {
                response.code shouldBe HTTP_FORBIDDEN
                findDetachedDocumentId(documentUuid) shouldBe id
            }
        }

        `when`("a coordinator, who has the inbox right but not the delete right, deletes the document") {
            val response = itestHttpClient.performDeleteRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten/$id",
                testUser = COORDINATOR_1
            )

            then("the request is forbidden and the document still exists") {
                response.code shouldBe HTTP_FORBIDDEN
                findDetachedDocumentId(documentUuid) shouldBe id
            }
        }

        `when`("a coordinator, who lacks the delete right, calls the bulk delete endpoint") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten/lijst/verwijderen",
                requestBodyAsString = JSONObject(mapOf("ids" to listOf(id))).toString(),
                testUser = COORDINATOR_1
            )

            then("the request is forbidden and the document still exists") {
                response.code shouldBe HTTP_FORBIDDEN
                findDetachedDocumentId(documentUuid) shouldBe id
            }
        }
    }

    given("A detached document and a terminated zaak") {
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val (terminatedZaakIdentificatie, terminatedZaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val documentUuid = detachNewDocument(zaakUuid, "bulkLinkNoRightsItest")
        val id = findDetachedDocumentId(documentUuid)
        itestHttpClient.performPatchRequest(
            url = "$ZAC_API_URI/zaken/zaak/$terminatedZaakUuid/afbreken",
            requestBodyAsString = """{ "zaakbeeindigRedenId": "ZAAK_NIET_ONTVANKELIJK" }""",
            testUser = BEHANDELAAR_1
        ).code shouldBe HTTP_OK

        `when`("a coordinator, who may not change a closed zaak, links the document to the terminated zaak") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten/lijst/koppelen",
                requestBodyAsString = JSONObject(
                    mapOf("ids" to listOf(id), "nieuweZaakID" to terminatedZaakIdentificatie)
                ).toString(),
                testUser = COORDINATOR_1
            )

            then("the document is reported as refused and stays detached") {
                response.code shouldBe HTTP_OK
                val responseJson = JSONObject(response.bodyAsString)
                responseJson.getJSONArray("verwerkt").toLongList() shouldBe emptyList()
                val failure = responseJson.getJSONArray("mislukt").getJSONObject(0)
                failure.getLong("id") shouldBe id
                failure.getString("foutcode") shouldBe "GEEN_RECHT"
                findDetachedDocumentId(documentUuid) shouldBe id
            }
        }
    }

    given("A locked detached document and a detached document that is linked to a zaak in Open Zaak again") {
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val lockedDocumentUuid = detachNewDocument(zaakUuid, "bulkDeleteLockedItest")
        val linkedDocumentUuid = detachNewDocument(zaakUuid, "bulkDeleteLinkedItest")
        val lockedId = findDetachedDocumentId(lockedDocumentUuid)
        val linkedId = findDetachedDocumentId(linkedDocumentUuid)
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/informatieobjecten/informatieobject/$lockedDocumentUuid/lock?zaak=$zaakUuid",
            requestBodyAsString = "",
            testUser = BEHANDELAAR_1
        ).code shouldBe HTTP_OK
        itestHttpClient.performZgwApiPostRequest(
            url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaakinformatieobjecten",
            requestBodyAsString = JSONObject(
                mapOf(
                    "zaak" to "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaken/$zaakUuid",
                    "informatieobject" to
                        "$OPEN_ZAAK_EXTERNAL_URI/documenten/api/v1/enkelvoudiginformatieobjecten/$linkedDocumentUuid",
                    "titel" to "fakeLinkTitle"
                )
            ).toString()
        ).code shouldBe HTTP_CREATED

        `when`("a recordmanager deletes both documents in bulk") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten/lijst/verwijderen",
                requestBodyAsString = JSONObject(mapOf("ids" to listOf(lockedId, linkedId))).toString(),
                testUser = RECORDMANAGER_1
            )

            then("neither is deleted and each is reported with its own reason") {
                response.code shouldBe HTTP_OK
                val responseJson = JSONObject(response.bodyAsString)
                responseJson.getJSONArray("verwerkt").toLongList() shouldBe emptyList()
                val failures = responseJson.getJSONArray("mislukt")
                (0 until failures.length())
                    .map(failures::getJSONObject)
                    .associate { it.getLong("id") to it.getString("foutcode") } shouldBe
                    mapOf(lockedId to "VERGRENDELD", linkedId to "REEDS_GEKOPPELD")
            }

            and("both documents still exist in Open Zaak and in the list") {
                listOf(lockedDocumentUuid, linkedDocumentUuid).forEach {
                    itestHttpClient.performZgwApiGetRequest(
                        url = "$OPEN_ZAAK_EXTERNAL_URI/documenten/api/v1/enkelvoudiginformatieobjecten/$it"
                    ).code shouldBe HTTP_OK
                }
                findDetachedDocumentId(lockedDocumentUuid) shouldBe lockedId
                findDetachedDocumentId(linkedDocumentUuid) shouldBe linkedId
            }
        }
    }

    given("Two detached documents, an id that does not exist and a zaak to link them to") {
        val (zaakIdentificatie, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val firstId = findDetachedDocumentId(detachNewDocument(zaakUuid, "bulkLinkItest1"))
        val secondId = findDetachedDocumentId(detachNewDocument(zaakUuid, "bulkLinkItest2"))

        `when`("the bulk link endpoint is called with the three ids") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/ontkoppeldedocumenten/lijst/koppelen",
                requestBodyAsString = JSONObject(
                    mapOf(
                        "ids" to listOf(firstId, unknownDetachedDocumentId, secondId),
                        "nieuweZaakID" to zaakIdentificatie
                    )
                ).toString(),
                testUser = RECORDMANAGER_1
            )

            then("the two documents are linked and the unknown id is reported as failed") {
                response.code shouldBe HTTP_OK
                val responseJson = JSONObject(response.bodyAsString)
                responseJson.getJSONArray("verwerkt").toLongList() shouldBe listOf(firstId, secondId)
                responseJson.getJSONArray("mislukt").getJSONObject(0).getLong("id") shouldBe unknownDetachedDocumentId
            }
        }
    }
})
