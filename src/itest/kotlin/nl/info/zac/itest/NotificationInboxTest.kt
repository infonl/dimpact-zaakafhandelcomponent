/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.util.awaitNotificationsHandled
import nl.info.zac.itest.util.queryZacDatabase
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

private const val TABLE = "zaakafhandelcomponent.ontvangen_notificatie"
private const val FIRST_CHANGE_MILLIS = 100L
private const val SECOND_CHANGE_MILLIS = 700L
private const val HANDLER_TABLE = "zaakafhandelcomponent.ontvangen_notificatie_handler"

class NotificationInboxTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()

    fun sendNotification(body: String) =
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/notificaties",
            headers = Headers.headersOf(
                "Content-Type",
                "application/json",
                "Authorization",
                OPEN_NOTIFICATIONS_API_SECRET_KEY
            ),
            requestBodyAsString = body
        )

    fun notificationBody(kanaal: String, resource: String, resourceUrl: String, actie: String) =
        JSONObject(
            mapOf(
                "kanaal" to kanaal,
                "resource" to resource,
                "resourceUrl" to resourceUrl,
                "hoofdObject" to resourceUrl,
                "actie" to actie,
                "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
            )
        ).toString()

    fun sendCloudEvent(zaakUuid: UUID, id: String, time: ZonedDateTime) =
        itestHttpClient.performPostRequest(
            url = "$ZAC_API_URI/notificaties",
            headers = Headers.headersOf("Authorization", OPEN_NOTIFICATIONS_API_SECRET_KEY),
            requestBody = JSONObject(
                mapOf(
                    "specversion" to "1.0",
                    "id" to id,
                    "source" to "urn:nld:oin:00000000000000000000:systeem:itest",
                    "type" to "nl.overheid.zaken.zaak.destroy",
                    "subject" to zaakUuid.toString(),
                    "time" to time.truncatedTo(ChronoUnit.SECONDS).toString(),
                    "data" to mapOf("hoofdObject" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid")
                )
            ).toString().toRequestBody("application/cloudevents+json".toMediaType())
        )

    fun sendBinaryCloudEvent(zaakUuid: UUID, id: String, time: ZonedDateTime) =
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/notificaties",
            headers = Headers.headersOf(
                "Content-Type", "application/json",
                "Authorization", OPEN_NOTIFICATIONS_API_SECRET_KEY,
                "ce-specversion", "1.0",
                "ce-id", id,
                "ce-source", "urn:nld:oin:00000000000000000000:systeem:itest",
                "ce-type", "nl.overheid.zaken.zaak.destroy",
                "ce-subject", zaakUuid.toString(),
                "ce-time", time.truncatedTo(ChronoUnit.SECONDS).toString()
            ),
            requestBodyAsString = JSONObject(
                mapOf("hoofdObject" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid")
            ).toString()
        )

    fun zaakDestroyBody(zaakUuid: UUID, aanmaakdatum: ZonedDateTime) = JSONObject(
        mapOf(
            "kanaal" to "zaken",
            "resource" to "zaak",
            "resourceUrl" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
            "hoofdObject" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
            "actie" to "destroy",
            "aanmaakdatum" to aanmaakdatum.toString()
        )
    ).toString()

    /**
     * The form and status of each delivery about the zaak, in the order of receipt. A CloudEvent names the zaak with
     * the URL that ZAC derives, so the deliveries are found by the UUID.
     */
    fun readFormsAndStatuses(zaakUuid: UUID) =
        queryZacDatabase(
            "SELECT vorm, status FROM $TABLE WHERE resource_url LIKE '%/$zaakUuid' ORDER BY id_ontvangen_notificatie"
        ).map { line -> line.split("|").map { it.trim() } }

    suspend fun awaitDeliveriesHandled(zaakUuid: UUID) = eventually(30.seconds) {
        val statuses = readFormsAndStatuses(zaakUuid).map { it[1] }
        statuses.shouldNotBeEmpty()
        (statuses - setOf("VERWERKT", "TWEELING")).shouldBeEmpty()
    }

    fun readNotifications(resourceUrl: String) =
        queryZacDatabase("SELECT status, pogingen FROM $TABLE WHERE resource_url = '$resourceUrl'")
            .map { line -> line.split("|").map { it.trim() } }

    fun readHandlers(resourceUrl: String) =
        queryZacDatabase(
            """
            SELECT handler.handler, handler.status, handler.laatste_fout
            FROM $HANDLER_TABLE handler JOIN $TABLE notification USING (id_ontvangen_notificatie)
            WHERE notification.resource_url = '$resourceUrl' ORDER BY handler.handler
            """.trimIndent().replace("\n", " ")
        ).map { line -> line.split("|").map { it.trim() } }

    given("A notification that a zaak was destroyed, which Open Notificaties delivers twice") {
        val zaakUrl = "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/${UUID.randomUUID()}"
        val body = notificationBody(kanaal = "zaken", resource = "zaak", resourceUrl = zaakUrl, actie = "destroy")

        `when`("ZAC receives both deliveries") {
            val responses = listOf(sendNotification(body), sendNotification(body))
            awaitNotificationsHandled(zaakUrl)

            then("both deliveries are acknowledged") {
                responses.map { it.code } shouldBe listOf(HTTP_NO_CONTENT, HTTP_NO_CONTENT)
            }

            and("ZAC stored it once and handled it in one attempt, with each handler that applies to it") {
                readNotifications(zaakUrl) shouldBe listOf(listOf("VERWERKT", "1"))
                readHandlers(zaakUrl).map { it.take(2) }.toSet() shouldContainAll setOf(
                    listOf("flowable-process-data", "GESLAAGD"),
                    listOf("indexing", "GESLAAGD"),
                    listOf("screen-events", "GESLAAGD")
                )
                readHandlers(zaakUrl).map { it[1] }.toSet() shouldBe setOf("GESLAAGD")
            }
        }
    }

    given("A classic notification that a zaak was destroyed, and after it the CloudEvent of the same change") {
        val zaakUuid = UUID.randomUUID()
        val aanmaakdatum = ZonedDateTime.now(ZoneId.of("UTC"))

        `when`("ZAC receives both") {
            val responses = listOf(
                sendNotification(zaakDestroyBody(zaakUuid, aanmaakdatum)),
                sendCloudEvent(zaakUuid, UUID.randomUUID().toString(), aanmaakdatum)
            )
            awaitDeliveriesHandled(zaakUuid)

            then("both are acknowledged, ZAC handles the classic notification and stores the CloudEvent as its twin") {
                responses.map { it.code } shouldBe listOf(HTTP_NO_CONTENT, HTTP_NO_CONTENT)
                readFormsAndStatuses(zaakUuid) shouldBe listOf(listOf("KLASSIEK", "VERWERKT"), listOf("CLOUDEVENT", "TWEELING"))
            }
        }
    }

    given("A CloudEvent in binary mode that a zaak was destroyed, and after it the classic notification of the change") {
        val zaakUuid = UUID.randomUUID()
        val aanmaakdatum = ZonedDateTime.now(ZoneId.of("UTC"))
        val cloudEventId = UUID.randomUUID().toString()

        `when`("ZAC receives both, and then the CloudEvent once more") {
            val responses = listOf(
                sendBinaryCloudEvent(zaakUuid, cloudEventId, aanmaakdatum),
                sendNotification(zaakDestroyBody(zaakUuid, aanmaakdatum)),
                sendBinaryCloudEvent(zaakUuid, cloudEventId, aanmaakdatum)
            )
            awaitDeliveriesHandled(zaakUuid)

            then("all are acknowledged, ZAC handles the CloudEvent, the classic notification is its twin, " +
                "and the redelivery is not stored again") {
                responses.map { it.code } shouldBe listOf(HTTP_NO_CONTENT, HTTP_NO_CONTENT, HTTP_NO_CONTENT)
                readFormsAndStatuses(zaakUuid) shouldBe listOf(listOf("CLOUDEVENT", "VERWERKT"), listOf("KLASSIEK", "TWEELING"))
            }
        }
    }

    given("A classic notification that a zaak was destroyed, which failed for good") {
        val zaakUuid = UUID.randomUUID()
        val aanmaakdatum = ZonedDateTime.now(ZoneId.of("UTC"))
        sendNotification(zaakDestroyBody(zaakUuid, aanmaakdatum))
        awaitDeliveriesHandled(zaakUuid)
        queryZacDatabase(
            "UPDATE $TABLE SET status = 'MISLUKT', pogingen = 10 WHERE resource_url LIKE '%/$zaakUuid'"
        )
        queryZacDatabase(
            "UPDATE $HANDLER_TABLE SET status = 'MISLUKT', pogingen = 5 WHERE handler = 'indexing' AND " +
                "id_ontvangen_notificatie IN (SELECT id_ontvangen_notificatie FROM $TABLE WHERE resource_url LIKE '%/$zaakUuid')"
        )

        `when`("ZAC receives the CloudEvent of the same change") {
            val response = sendCloudEvent(zaakUuid, UUID.randomUUID().toString(), aanmaakdatum)
            awaitDeliveriesHandled(zaakUuid)

            then(
                "it is acknowledged and stored as the twin, and ZAC handles the classic notification again with a " +
                    "fresh number of attempts, as for a delivery of the notification itself"
            ) {
                response.code shouldBe HTTP_NO_CONTENT
                readFormsAndStatuses(zaakUuid) shouldBe listOf(listOf("KLASSIEK", "VERWERKT"), listOf("CLOUDEVENT", "TWEELING"))
                queryZacDatabase(
                    "SELECT pogingen FROM $TABLE WHERE vorm = 'KLASSIEK' AND resource_url LIKE '%/$zaakUuid'"
                ).map { it.trim() } shouldBe listOf("1")
                queryZacDatabase(
                    "SELECT handler.status, handler.pogingen FROM $HANDLER_TABLE handler JOIN $TABLE notification " +
                        "USING (id_ontvangen_notificatie) WHERE handler.handler = 'indexing' AND " +
                        "notification.resource_url LIKE '%/$zaakUuid'"
                ).map { line -> line.split("|").map { it.trim() } } shouldBe listOf(listOf("GESLAAGD", "1"))
            }
        }
    }

    given("A classic notification that a zaak was destroyed with its CloudEvent twin, after which the notification failed for good") {
        val zaakUuid = UUID.randomUUID()
        val aanmaakdatum = ZonedDateTime.now(ZoneId.of("UTC"))
        val cloudEventId = UUID.randomUUID().toString()
        sendNotification(zaakDestroyBody(zaakUuid, aanmaakdatum))
        sendCloudEvent(zaakUuid, cloudEventId, aanmaakdatum)
        awaitDeliveriesHandled(zaakUuid)
        queryZacDatabase(
            "UPDATE $TABLE SET status = 'MISLUKT', pogingen = 10 WHERE vorm = 'KLASSIEK' AND resource_url LIKE '%/$zaakUuid'"
        )
        queryZacDatabase(
            "UPDATE $HANDLER_TABLE SET status = 'MISLUKT', pogingen = 5 WHERE handler = 'indexing' AND " +
                "id_ontvangen_notificatie IN (SELECT id_ontvangen_notificatie FROM $TABLE WHERE resource_url LIKE '%/$zaakUuid')"
        )

        `when`("Open Notificaties delivers the CloudEvent once more") {
            val response = sendCloudEvent(zaakUuid, cloudEventId, aanmaakdatum)
            awaitDeliveriesHandled(zaakUuid)

            then(
                "it is acknowledged and not stored again, and ZAC handles the classic notification again with a " +
                    "fresh number of attempts, as for a first delivery of the twin"
            ) {
                response.code shouldBe HTTP_NO_CONTENT
                readFormsAndStatuses(zaakUuid) shouldBe listOf(listOf("KLASSIEK", "VERWERKT"), listOf("CLOUDEVENT", "TWEELING"))
                queryZacDatabase(
                    "SELECT pogingen FROM $TABLE WHERE vorm = 'KLASSIEK' AND resource_url LIKE '%/$zaakUuid'"
                ).map { it.trim() } shouldBe listOf("1")
                queryZacDatabase(
                    "SELECT handler.status, handler.pogingen FROM $HANDLER_TABLE handler JOIN $TABLE notification " +
                        "USING (id_ontvangen_notificatie) WHERE handler.handler = 'indexing' AND " +
                        "notification.resource_url LIKE '%/$zaakUuid'"
                ).map { line -> line.split("|").map { it.trim() } } shouldBe listOf(listOf("GESLAAGD", "1"))
            }
        }
    }

    given("A classic notification that a zaak was destroyed with its CloudEvent twin, after which the notification was removed") {
        val zaakUuid = UUID.randomUUID()
        val aanmaakdatum = ZonedDateTime.now(ZoneId.of("UTC"))
        sendNotification(zaakDestroyBody(zaakUuid, aanmaakdatum))
        sendCloudEvent(zaakUuid, UUID.randomUUID().toString(), aanmaakdatum)
        awaitDeliveriesHandled(zaakUuid)
        queryZacDatabase("DELETE FROM $TABLE WHERE vorm = 'KLASSIEK' AND resource_url LIKE '%/$zaakUuid'")

        `when`("Open Notificaties delivers the classic notification once more") {
            val response = sendNotification(zaakDestroyBody(zaakUuid, aanmaakdatum))
            awaitDeliveriesHandled(zaakUuid)

            then("ZAC handles it, instead of storing it as the twin of the twin that is left") {
                response.code shouldBe HTTP_NO_CONTENT
                readFormsAndStatuses(zaakUuid) shouldBe listOf(listOf("CLOUDEVENT", "TWEELING"), listOf("KLASSIEK", "VERWERKT"))
            }
        }
    }

    given("Two changes of a zaak in the same second, each delivered as a classic notification and as a CloudEvent") {
        val zaakUuid = UUID.randomUUID()
        val secondStart = ZonedDateTime.now(ZoneId.of("UTC")).truncatedTo(ChronoUnit.SECONDS)

        `when`("ZAC receives all four") {
            sendNotification(zaakDestroyBody(zaakUuid, secondStart.plus(Duration.ofMillis(FIRST_CHANGE_MILLIS))))
            sendNotification(zaakDestroyBody(zaakUuid, secondStart.plus(Duration.ofMillis(SECOND_CHANGE_MILLIS))))
            sendCloudEvent(zaakUuid, UUID.randomUUID().toString(), secondStart)
            sendCloudEvent(zaakUuid, UUID.randomUUID().toString(), secondStart)
            awaitDeliveriesHandled(zaakUuid)

            then("ZAC handles one delivery of each change and stores the other two as their twins") {
                readFormsAndStatuses(zaakUuid) shouldBe listOf(
                    listOf("KLASSIEK", "VERWERKT"),
                    listOf("KLASSIEK", "VERWERKT"),
                    listOf("CLOUDEVENT", "TWEELING"),
                    listOf("CLOUDEVENT", "TWEELING")
                )
            }
        }
    }

    given("A classic notification and a CloudEvent of the destroy of two different zaken in the same second") {
        val firstZaakUuid = UUID.randomUUID()
        val secondZaakUuid = UUID.randomUUID()
        val aanmaakdatum = ZonedDateTime.now(ZoneId.of("UTC"))

        `when`("ZAC receives both") {
            sendNotification(zaakDestroyBody(firstZaakUuid, aanmaakdatum))
            sendCloudEvent(secondZaakUuid, UUID.randomUUID().toString(), aanmaakdatum)
            awaitDeliveriesHandled(firstZaakUuid)
            awaitDeliveriesHandled(secondZaakUuid)

            then("ZAC handles both") {
                readFormsAndStatuses(firstZaakUuid) shouldBe listOf(listOf("KLASSIEK", "VERWERKT"))
                readFormsAndStatuses(secondZaakUuid) shouldBe listOf(listOf("CLOUDEVENT", "VERWERKT"))
            }
        }
    }

    given("A notification that a zaaktype was created, while the zaaktype does not exist in Open Zaak") {
        val zaaktypeUrl = "$OPEN_ZAAK_BASE_URI/catalogi/api/v1/zaaktypen/${UUID.randomUUID()}"
        val body = notificationBody(kanaal = "zaaktypen", resource = "zaaktype", resourceUrl = zaaktypeUrl, actie = "create")

        `when`("ZAC receives it") {
            val response = sendNotification(body)

            then("it is acknowledged") {
                response.code shouldBe HTTP_NO_CONTENT
            }

            and(
                "it is handled in one attempt, because the zaaktype handler counts as succeeded when its zaaktype no " +
                    "longer exists, and is not retried"
            ) {
                eventually(30.seconds) {
                    readNotifications(zaaktypeUrl) shouldBe listOf(listOf("VERWERKT", "1"))
                    readHandlers(zaaktypeUrl).single { it[0] == "zaaktype" }.take(2) shouldBe listOf("zaaktype", "GESLAAGD")
                }
            }
        }
    }
})
