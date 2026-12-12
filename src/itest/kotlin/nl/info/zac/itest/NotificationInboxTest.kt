/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.util.awaitNotificationsHandled
import nl.info.zac.itest.util.queryZacDatabase
import okhttp3.Headers
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

private const val TABLE = "zaakafhandelcomponent.ontvangen_notificatie"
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

    given("A notification that a zaaktype was created, while the zaaktype does not exist in Open Zaak") {
        val zaaktypeUrl = "$OPEN_ZAAK_BASE_URI/catalogi/api/v1/zaaktypen/${UUID.randomUUID()}"
        val body = notificationBody(kanaal = "zaaktypen", resource = "zaaktype", resourceUrl = zaaktypeUrl, actie = "create")

        `when`("ZAC receives it") {
            val response = sendNotification(body)

            then("it is acknowledged, because ZAC stored it and retries the failed handler itself") {
                response.code shouldBe HTTP_NO_CONTENT
            }

            and("the failed handler and its error are recorded, and the notification is scheduled for another attempt") {
                eventually(30.seconds) {
                    readNotifications(zaaktypeUrl) shouldBe listOf(listOf("TE_VERWERKEN", "1"))
                    readHandlers(zaaktypeUrl).single { it[0] == "zaaktype" }.let { (_, status, lastError) ->
                        status shouldBe "MISLUKT"
                        lastError.isNotBlank() shouldBe true
                    }
                }
            }
        }
    }
})
