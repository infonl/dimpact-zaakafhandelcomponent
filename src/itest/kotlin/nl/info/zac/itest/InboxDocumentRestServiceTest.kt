/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.nondeterministic.continually
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.DocumentHelper
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.OpenZaakClient
import nl.info.zac.itest.client.ZaakHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_URI
import nl.info.zac.itest.config.ItestConfiguration.TEST_PDF_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.util.todayInUtc
import okhttp3.Headers
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

@Suppress("MagicNumber")
class InboxDocumentRestServiceTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val maxResults = 10
    val zacClient = ZacClient(itestHttpClient)
    val openZaakClient = OpenZaakClient(itestHttpClient)
    val documentHelper = DocumentHelper(zacClient)
    val zaakHelper = ZaakHelper(zacClient)

    fun createDocumentInOpenZaak(title: String, creatiedatum: LocalDate = todayInUtc()): JSONObject {
        val response = openZaakClient.createEnkelvoudigInformatieobject(
            fileName = TEST_PDF_FILE_NAME,
            title = title,
            creatiedatum = creatiedatum
        )
        response.code shouldBe HTTP_CREATED
        return JSONObject(response.bodyAsString)
    }

    fun JSONObject.documentUuid() = getString("url").substringAfterLast("/").let(UUID::fromString)

    fun linkDocumentToZaakInOpenZaak(zaakUuid: UUID, documentUrl: String): UUID {
        val response = itestHttpClient.performZgwApiPostRequest(
            url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaakinformatieobjecten",
            requestBodyAsString = JSONObject(
                mapOf(
                    "zaak" to "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaken/$zaakUuid",
                    "informatieobject" to documentUrl,
                    "titel" to "fakeLinkTitle"
                )
            ).toString()
        )
        response.code shouldBe HTTP_CREATED
        return JSONObject(response.bodyAsString).getString("url").substringAfterLast("/").let(UUID::fromString)
    }

    fun sendZaakinformatieobjectCreateNotification(zaakUuid: UUID, zaakinformatieobjectUuid: UUID) {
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
                    "resourceUrl" to
                        "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaakinformatieobjecten/$zaakinformatieobjectUuid",
                    "actie" to "create",
                    "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
                )
            ).toString()
        ).code shouldBe HTTP_NO_CONTENT
    }

    fun listInboxDocumentUuids(filters: Map<String, Any>): List<UUID> {
        val response = itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/inboxdocumenten",
            requestBodyAsString = JSONObject(mapOf("page" to 0, "maxResults" to maxResults) + filters).toString(),
            testUser = COORDINATOR_1
        )
        response.code shouldBe HTTP_OK
        val resultaten = JSONObject(response.bodyAsString).getJSONArray("resultaten")
        return (0 until resultaten.length()).map {
            resultaten.getJSONObject(it).getString("enkelvoudiginformatieobjectUUID").let(UUID::fromString)
        }
    }

    given("a document is created directly in Open Zaak without being linked to a zaak") {
        val uniqueTitle = "inbox-doc-itest-${UUID.randomUUID()}"
        val createResponse = openZaakClient.createEnkelvoudigInformatieobject(
            fileName = TEST_PDF_FILE_NAME,
            title = uniqueTitle
        )
        logger.info { "createEnkelvoudigInformatieobject response: ${createResponse.bodyAsString}" }
        createResponse.code shouldBe HTTP_CREATED
        val documentUuid = JSONObject(createResponse.bodyAsString).getString("url")
            .substringAfterLast("/").run(UUID::fromString)

        `when`("a create notification is sent to ZAC for that document") {
            documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(documentUuid)

            then("the document should appear in the inbox documents list") {
                eventually(10.seconds) {
                    val listResponse = itestHttpClient.performPutRequest(
                        url = "$ZAC_API_URI/inboxdocumenten",
                        requestBodyAsString = JSONObject(
                            mapOf(
                                "page" to 0,
                                "maxResults" to maxResults,
                                "titel" to uniqueTitle
                            )
                        ).toString(),
                        testUser = COORDINATOR_1
                    )
                    listResponse.code shouldBe HTTP_OK
                    with(JSONObject(listResponse.bodyAsString)) {
                        getInt("totaal") shouldBe 1
                        getJSONArray("resultaten").getJSONObject(0).apply {
                            getString("enkelvoudiginformatieobjectUUID") shouldBe documentUuid.toString()
                            getString("titel") shouldBe uniqueTitle
                        }
                    }
                }
            }
        }

        `when`("a raadpleger, who lacks the inbox right, lists the inbox documents") {
            val listResponse = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/inboxdocumenten",
                requestBodyAsString = JSONObject(
                    mapOf(
                        "page" to 0,
                        "maxResults" to maxResults,
                        "titel" to uniqueTitle
                    )
                ).toString(),
                testUser = RAADPLEGER_1
            )

            then("the request is forbidden") {
                listResponse.code shouldBe HTTP_FORBIDDEN
            }
        }
    }

    given("a document is created directly in Open Zaak and its create notification reaches ZAC twice") {
        val uniqueTitle = "inbox-doc-twice-itest-${UUID.randomUUID()}"
        val documentUuid = createDocumentInOpenZaak(uniqueTitle).documentUuid()

        `when`("ZAC receives the create notification of that document a second time") {
            documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(documentUuid)
            documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(documentUuid)

            then("both notifications are acknowledged and the inbox holds one inbox document for it") {
                eventually(10.seconds) {
                    listInboxDocumentUuids(mapOf("titel" to uniqueTitle)) shouldBe listOf(documentUuid)
                }
                continually(3.seconds) {
                    listInboxDocumentUuids(mapOf("titel" to uniqueTitle)) shouldBe listOf(documentUuid)
                }
            }
        }
    }

    given("a document is created in the document register and appears in the inbox documents list") {
        val uniqueTitle = "inbox-doc-delete-itest-${UUID.randomUUID()}"
        val createResponse = openZaakClient.createEnkelvoudigInformatieobject(
            fileName = TEST_PDF_FILE_NAME,
            title = uniqueTitle
        )
        logger.info { "createEnkelvoudigInformatieobject response: ${createResponse.bodyAsString}" }
        createResponse.code shouldBe HTTP_CREATED
        val documentUuid = JSONObject(createResponse.bodyAsString).getString("url")
            .substringAfterLast("/").run(UUID::fromString)
        documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(documentUuid)
        var inboxDocumentId = 0L
        eventually(10.seconds) {
            val listResponse = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/inboxdocumenten",
                requestBodyAsString = JSONObject(
                    mapOf(
                        "page" to 0,
                        "maxResults" to maxResults,
                        "titel" to uniqueTitle
                    )
                ).toString(),
                testUser = COORDINATOR_1
            )
            listResponse.code shouldBe HTTP_OK
            JSONObject(listResponse.bodyAsString).run {
                getInt("totaal") shouldBe 1
                inboxDocumentId = getJSONArray("resultaten").getJSONObject(0).getLong("id")
            }
        }

        `when`("a behandelaar, who lacks the inbox right, deletes the inbox document") {
            val deleteResponse = itestHttpClient.performDeleteRequest(
                url = "$ZAC_API_URI/inboxdocumenten/$inboxDocumentId",
                testUser = BEHANDELAAR_1
            )

            then("the request is forbidden and the inbox document still appears in the inbox documents list") {
                deleteResponse.code shouldBe HTTP_FORBIDDEN
                val listResponse = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/inboxdocumenten",
                    requestBodyAsString = JSONObject(
                        mapOf(
                            "page" to 0,
                            "maxResults" to maxResults,
                            "titel" to uniqueTitle
                        )
                    ).toString(),
                    testUser = COORDINATOR_1
                )
                listResponse.code shouldBe HTTP_OK
                JSONObject(listResponse.bodyAsString).getInt("totaal") shouldBe 1
            }
        }

        `when`("the inbox document is deleted") {
            val deleteResponse = itestHttpClient.performDeleteRequest(
                url = "$ZAC_API_URI/inboxdocumenten/$inboxDocumentId",
                testUser = COORDINATOR_1
            )

            then("the inbox document should no longer appear in the inbox documents list") {
                deleteResponse.code shouldBe HTTP_OK
                JSONObject(deleteResponse.bodyAsString).getBoolean("isInformatieobjectDeleted") shouldBe true
                val listResponse = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/inboxdocumenten",
                    requestBodyAsString = JSONObject(
                        mapOf(
                            "page" to 0,
                            "maxResults" to maxResults,
                            "titel" to uniqueTitle
                        )
                    ).toString(),
                    testUser = COORDINATOR_1
                )
                listResponse.code shouldBe HTTP_OK
                JSONObject(listResponse.bodyAsString).getInt("totaal") shouldBe 0
            }

            and("the get enkelvoudig informatie object endpoint is called for the deleted document") {
                val getResponse = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/informatieobjecten/informatieobject/$documentUuid/",
                    testUser = COORDINATOR_1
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

    given("an inbox document whose document has since been linked to a zaak in Open Zaak") {
        val uniqueTitle = "inbox-doc-linked-itest-${UUID.randomUUID()}"
        val createResponse = openZaakClient.createEnkelvoudigInformatieobject(
            fileName = TEST_PDF_FILE_NAME,
            title = uniqueTitle
        )
        logger.info { "createEnkelvoudigInformatieobject response: ${createResponse.bodyAsString}" }
        createResponse.code shouldBe HTTP_CREATED
        val documentUrl = JSONObject(createResponse.bodyAsString).getString("url")
        val documentUuid = documentUrl.substringAfterLast("/").run(UUID::fromString)
        documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(documentUuid)
        val listRequestBody = JSONObject(
            mapOf(
                "page" to 0,
                "maxResults" to maxResults,
                "titel" to uniqueTitle
            )
        ).toString()
        var inboxDocumentId = 0L
        eventually(10.seconds) {
            val listResponse = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/inboxdocumenten",
                requestBodyAsString = listRequestBody,
                testUser = COORDINATOR_1
            )
            listResponse.code shouldBe HTTP_OK
            JSONObject(listResponse.bodyAsString).run {
                getInt("totaal") shouldBe 1
                inboxDocumentId = getJSONArray("resultaten").getJSONObject(0).getLong("id")
            }
        }
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        itestHttpClient.performZgwApiPostRequest(
            url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaakinformatieobjecten",
            requestBodyAsString = JSONObject(
                mapOf(
                    "zaak" to "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaken/$zaakUuid",
                    "informatieobject" to documentUrl,
                    "titel" to uniqueTitle
                )
            ).toString()
        ).run {
            logger.info { "Create zaakinformatieobject response: $bodyAsString" }
            code shouldBe HTTP_CREATED
        }

        `when`("the inbox document is deleted") {
            val deleteResponse = itestHttpClient.performDeleteRequest(
                url = "$ZAC_API_URI/inboxdocumenten/$inboxDocumentId",
                testUser = COORDINATOR_1
            )

            then("only the inbox document is deleted and the document itself is kept") {
                logger.info { "Response: ${deleteResponse.bodyAsString}" }
                deleteResponse.code shouldBe HTTP_OK
                JSONObject(deleteResponse.bodyAsString).getBoolean("isInformatieobjectDeleted") shouldBe false
                val listResponse = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/inboxdocumenten",
                    requestBodyAsString = listRequestBody,
                    testUser = COORDINATOR_1
                )
                listResponse.code shouldBe HTTP_OK
                JSONObject(listResponse.bodyAsString).getInt("totaal") shouldBe 0
            }

            and("the document can still be read from Open Zaak") {
                itestHttpClient.performZgwApiGetRequest(
                    url = "$OPEN_ZAAK_EXTERNAL_URI/documenten/api/v1/enkelvoudiginformatieobjecten/$documentUuid"
                ).code shouldBe HTTP_OK
            }
        }
    }

    given("an inbox document whose document is then linked to a zaak in Open Zaak") {
        val uniqueTitle = "inbox-doc-link-notification-itest-${UUID.randomUUID()}"
        val document = createDocumentInOpenZaak(uniqueTitle)
        documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(document.documentUuid())
        eventually(10.seconds) {
            listInboxDocumentUuids(mapOf("titel" to uniqueTitle)) shouldBe listOf(document.documentUuid())
        }
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        val zaakinformatieobjectUuid = linkDocumentToZaakInOpenZaak(zaakUuid, document.getString("url"))

        `when`("the create notification of the zaakinformatieobject is sent to ZAC") {
            sendZaakinformatieobjectCreateNotification(zaakUuid, zaakinformatieobjectUuid)

            then("the inbox document is removed") {
                eventually(10.seconds) {
                    listInboxDocumentUuids(mapOf("titel" to uniqueTitle)) shouldBe emptyList()
                }
            }
        }
    }

    given("a document that is already linked to a zaak in Open Zaak") {
        val uniqueTitle = "inbox-doc-already-linked-itest-${UUID.randomUUID()}"
        val document = createDocumentInOpenZaak(uniqueTitle)
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )
        linkDocumentToZaakInOpenZaak(zaakUuid, document.getString("url"))

        `when`("the create notification of the document is sent to ZAC") {
            documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(document.documentUuid())

            then("no inbox document is created") {
                listInboxDocumentUuids(mapOf("titel" to uniqueTitle)) shouldBe emptyList()
            }
        }
    }

    given("two inbox documents with their own identificatie and creatiedatum") {
        val uniqueToken = UUID.randomUUID().toString()
        val oldCreationDate = LocalDate.of(2001, 2, 3)
        val oldDocument = createDocumentInOpenZaak("Inbox Filter Itest $uniqueToken Oud", oldCreationDate)
        val newDocument = createDocumentInOpenZaak("Inbox Filter Itest $uniqueToken Nieuw")
        val oldDocumentUuid = oldDocument.documentUuid()
        val newDocumentUuid = newDocument.documentUuid()
        documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(oldDocumentUuid)
        documentHelper.sendEnkelvoudigInformatieobjectCreateNotification(newDocumentUuid)
        val titleFilter = "titel" to "INBOX filter itest $uniqueToken"
        eventually(10.seconds) {
            listInboxDocumentUuids(mapOf(titleFilter)) shouldContainExactlyInAnyOrder
                listOf(oldDocumentUuid, newDocumentUuid)
        }

        `when`("the list is filtered on part of the titel in another case and on a blank identificatie") {
            val documentUuids = listInboxDocumentUuids(mapOf(titleFilter, "identificatie" to "  "))

            then("both documents are listed") {
                documentUuids shouldContainExactlyInAnyOrder listOf(oldDocumentUuid, newDocumentUuid)
            }
        }

        `when`("the list is filtered on the identificatie of one document") {
            val documentUuids = listInboxDocumentUuids(
                mapOf(titleFilter, "identificatie" to oldDocument.getString("identificatie"))
            )

            then("only that document is listed") {
                documentUuids shouldBe listOf(oldDocumentUuid)
            }
        }

        listOf(
            Triple(
                "from and through the older creatiedatum",
                mapOf("from" to "$oldCreationDate", "through" to "$oldCreationDate"),
                oldDocumentUuid
            ),
            Triple("through the older creatiedatum", mapOf("through" to "$oldCreationDate"), oldDocumentUuid),
            Triple(
                "from the day after the older creatiedatum",
                mapOf("from" to "${oldCreationDate.plusDays(1)}"),
                newDocumentUuid
            )
        ).forEach { (description, dateRange, expectedDocumentUuid) ->
            `when`("the list is filtered on a creatiedatum $description") {
                val documentUuids = listInboxDocumentUuids(
                    mapOf(titleFilter, "creatiedatum" to JSONObject(dateRange))
                )

                then("only the document within that range is listed") {
                    documentUuids shouldBe listOf(expectedDocumentUuid)
                }
            }
        }
    }
})
