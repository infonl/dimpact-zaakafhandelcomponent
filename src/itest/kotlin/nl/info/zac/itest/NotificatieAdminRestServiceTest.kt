/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.TestUser
import nl.info.zac.itest.util.queryZacDatabase
import okhttp3.Headers
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

private const val TABLE = "zaakafhandelcomponent.ontvangen_notificatie"
private const val HANDLER_TABLE = "zaakafhandelcomponent.ontvangen_notificatie_handler"

class NotificatieAdminRestServiceTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zaaktypeUrl = "$OPEN_ZAAK_BASE_URI/catalogi/api/v1/zaaktypen/${UUID.randomUUID()}"

    fun notificationId() =
        queryZacDatabase("SELECT id_ontvangen_notificatie FROM $TABLE WHERE resource_url = '$zaaktypeUrl'")
            .single().trim().toLong()

    fun readNotification() =
        queryZacDatabase("SELECT status, pogingen FROM $TABLE WHERE resource_url = '$zaaktypeUrl'")
            .single().split("|").map { it.trim() }

    fun readHandlers() =
        queryZacDatabase(
            "SELECT handler, status, pogingen FROM $HANDLER_TABLE " +
                "WHERE id_ontvangen_notificatie = ${notificationId()} ORDER BY handler"
        ).map { line -> line.split("|").map { it.trim() } }

    fun postEmpty(url: String, testUser: TestUser) =
        itestHttpClient.performPostRequest(url = url, requestBody = "".toRequestBody(null), testUser = testUser)

    given(
        "A zaaktype create notification whose zaaktype handler failed because the zaaktype does not exist, and that " +
            "is set to failed for good in the database as the worker sets it after the last of hours of attempts"
    ) {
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
                    "kanaal" to "zaaktypen",
                    "resource" to "zaaktype",
                    "resourceUrl" to zaaktypeUrl,
                    "hoofdObject" to zaaktypeUrl,
                    "actie" to "create",
                    "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
                )
            ).toString()
        ).code shouldBe HTTP_NO_CONTENT
        eventually(30.seconds) {
            readHandlers().single { it[0] == "zaaktype" }[1] shouldBe "MISLUKT"
            readNotification() shouldBe listOf("TE_VERWERKEN", "1")
        }
        queryZacDatabase(
            "UPDATE $HANDLER_TABLE SET pogingen = 10 " +
                "WHERE id_ontvangen_notificatie = ${notificationId()} AND handler = 'zaaktype'"
        )
        queryZacDatabase(
            "UPDATE $TABLE SET status = 'MISLUKT', pogingen = 10 WHERE id_ontvangen_notificatie = ${notificationId()}"
        )
        val handlersBefore = readHandlers()

        `when`("a behandelaar lists the failed notifications") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/admin/notificaties/mislukt",
                testUser = BEHANDELAAR_1
            )

            then("it is refused, because only a beheerder may") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("a behandelaar has it handled again") {
            val response = postEmpty("$ZAC_API_URI/admin/notificaties/${notificationId()}/opnieuw-verwerken", BEHANDELAAR_1)

            then("it is refused, because only a beheerder may") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("a behandelaar has all failed notifications handled again") {
            val response = postEmpty("$ZAC_API_URI/admin/notificaties/mislukt/opnieuw-verwerken", BEHANDELAAR_1)

            then("it is refused, because only a beheerder may") {
                response.code shouldBe HTTP_FORBIDDEN
                readNotification() shouldBe listOf("MISLUKT", "10")
            }
        }

        `when`("a beheerder lists the failed notifications") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/admin/notificaties/mislukt?page=0&rows=100",
                testUser = BEHEERDER_1
            )

            then("the list holds the notification with its failed zaaktype handler") {
                response.code shouldBe HTTP_OK
                val results = JSONObject(response.bodyAsString).getJSONArray("resultaten")
                val notification = (0 until results.length()).map { results.getJSONObject(it) }
                    .single { it.getString("resourceUrl") == zaaktypeUrl }
                notification.getLong("id") shouldBe notificationId()
                notification.getJSONArray("mislukteHandlers").getJSONObject(0).getString("naam") shouldBe "zaaktype"
            }
        }

        `when`("a beheerder has a notification handled again that does not exist") {
            val response = postEmpty("$ZAC_API_URI/admin/notificaties/999999999/opnieuw-verwerken", BEHEERDER_1)

            then("the answer is 404") {
                response.code shouldBe HTTP_NOT_FOUND
            }
        }

        `when`("a beheerder has it handled again") {
            val response = postEmpty("$ZAC_API_URI/admin/notificaties/${notificationId()}/opnieuw-verwerken", BEHEERDER_1)

            then(
                "it is accepted, and the worker runs only the failed handler again, with a fresh number of attempts " +
                    "for the notification and for that handler"
            ) {
                response.code shouldBe HTTP_NO_CONTENT
                eventually(30.seconds) {
                    readNotification() shouldBe listOf("TE_VERWERKEN", "1")
                    readHandlers().single { it[0] == "zaaktype" } shouldBe listOf("zaaktype", "MISLUKT", "1")
                }
                readHandlers().filter { it[0] != "zaaktype" } shouldBe handlersBefore.filter { it[0] != "zaaktype" }
            }

            and("having it handled again a second time is refused, because it no longer failed for good") {
                postEmpty("$ZAC_API_URI/admin/notificaties/${notificationId()}/opnieuw-verwerken", BEHEERDER_1)
                    .code shouldBe HTTP_CONFLICT
            }
        }
    }
})
