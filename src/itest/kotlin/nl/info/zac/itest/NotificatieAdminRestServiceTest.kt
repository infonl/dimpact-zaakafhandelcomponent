/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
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
private const val MAX_ATTEMPTS = 10

/**
 * Isolated, because handling all failed notifications again also schedules the failed notifications of other specs.
 */
@Isolate
class NotificatieAdminRestServiceTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()

    fun notificationId(zaaktypeUrl: String) =
        queryZacDatabase("SELECT id_ontvangen_notificatie FROM $TABLE WHERE resource_url = '$zaaktypeUrl'")
            .single().trim().toLong()

    fun readNotification(zaaktypeUrl: String) =
        queryZacDatabase("SELECT status, pogingen FROM $TABLE WHERE resource_url = '$zaaktypeUrl'")
            .single().split("|").map { it.trim() }

    fun readHandlers(zaaktypeUrl: String) =
        queryZacDatabase(
            "SELECT handler, status, pogingen FROM $HANDLER_TABLE " +
                "WHERE id_ontvangen_notificatie = ${notificationId(zaaktypeUrl)} ORDER BY handler"
        ).map { line -> line.split("|").map { it.trim() } }

    fun postEmpty(url: String, testUser: TestUser) =
        itestHttpClient.performPostRequest(url = url, requestBody = "".toRequestBody(null), testUser = testUser)

    fun listFailedPageAsBeheerder(page: Int, rows: Int): JSONObject {
        val response = itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/admin/notificaties/mislukt?page=$page&rows=$rows",
            testUser = BEHEERDER_1
        )
        response.code shouldBe HTTP_OK
        return JSONObject(response.bodyAsString)
    }

    fun JSONObject.results(): List<JSONObject> =
        getJSONArray("resultaten").let { results -> (0 until results.length()).map { results.getJSONObject(it) } }

    fun listFailedAsBeheerder(): List<JSONObject> = listFailedPageAsBeheerder(page = 0, rows = 100).results()

    fun countFailedInDatabase() =
        queryZacDatabase("SELECT count(*) FROM $TABLE WHERE status = 'MISLUKT'").single().trim().toLong()

    fun setLastAttemptInDays(zaaktypeUrl: String, days: Int) =
        queryZacDatabase(
            "UPDATE $TABLE SET laatste_poging_op = now() + interval '$days days' WHERE resource_url = '$zaaktypeUrl'"
        )

    /**
     * A handler cannot be made to fail on purpose in the itest environment, so the state that the worker leaves is set
     * in the database directly.
     */
    suspend fun createFailedNotification(
        handlerCode: String = "zaaktype",
        handlerStatus: String = "MISLUKT",
        handlerAttempts: Int = MAX_ATTEMPTS
    ): String {
        val zaaktypeUrl = "$OPEN_ZAAK_BASE_URI/catalogi/api/v1/zaaktypen/${UUID.randomUUID()}"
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
            readNotification(zaaktypeUrl) shouldBe listOf("VERWERKT", "1")
        }
        val id = notificationId(zaaktypeUrl)
        queryZacDatabase(
            "UPDATE $HANDLER_TABLE SET status = '$handlerStatus', handler = '$handlerCode', " +
                "pogingen = $handlerAttempts " +
                "WHERE id_ontvangen_notificatie = $id AND handler = 'zaaktype'"
        )
        queryZacDatabase(
            "UPDATE $TABLE SET status = 'MISLUKT', pogingen = $MAX_ATTEMPTS WHERE id_ontvangen_notificatie = $id"
        )
        return zaaktypeUrl
    }

    given(
        "A zaaktype create notification whose zaaktype handler failed for good, and that therefore failed for good itself"
    ) {
        val zaaktypeUrl = createFailedNotification()
        val handlersBefore = readHandlers(zaaktypeUrl)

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
            val response = postEmpty(
                "$ZAC_API_URI/admin/notificaties/${notificationId(zaaktypeUrl)}/opnieuw-verwerken",
                BEHANDELAAR_1
            )

            then("it is refused, because only a beheerder may") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("a behandelaar has all failed notifications handled again") {
            val response = postEmpty("$ZAC_API_URI/admin/notificaties/mislukt/opnieuw-verwerken", BEHANDELAAR_1)

            then("it is refused, because only a beheerder may") {
                response.code shouldBe HTTP_FORBIDDEN
                readNotification(zaaktypeUrl) shouldBe listOf("MISLUKT", "$MAX_ATTEMPTS")
            }
        }

        `when`("a beheerder lists the failed notifications") {
            val failedNotifications = listFailedAsBeheerder()

            then("the list holds the notification, readable, with its failed zaaktype handler") {
                val notification = failedNotifications.single { it.getString("resourceUrl") == zaaktypeUrl }
                notification.getLong("id") shouldBe notificationId(zaaktypeUrl)
                notification.getBoolean("isLeesbaar") shouldBe true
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
            val response = postEmpty(
                "$ZAC_API_URI/admin/notificaties/${notificationId(zaaktypeUrl)}/opnieuw-verwerken",
                BEHEERDER_1
            )

            then(
                "it is accepted, and the worker runs only the failed handler again, with a fresh number of attempts " +
                    "for the notification and for that handler, which skips the zaaktype that does not exist"
            ) {
                response.code shouldBe HTTP_NO_CONTENT
                eventually(30.seconds) {
                    readNotification(zaaktypeUrl) shouldBe listOf("VERWERKT", "1")
                    readHandlers(zaaktypeUrl).single { it[0] == "zaaktype" } shouldBe listOf("zaaktype", "GESLAAGD", "1")
                }
                readHandlers(zaaktypeUrl).filter { it[0] != "zaaktype" } shouldBe
                    handlersBefore.filter { it[0] != "zaaktype" }
            }
        }

        `when`("a beheerder has it handled again a second time") {
            val response = postEmpty(
                "$ZAC_API_URI/admin/notificaties/${notificationId(zaaktypeUrl)}/opnieuw-verwerken",
                BEHEERDER_1
            )

            then("it is refused with 409, because it no longer failed for good") {
                response.code shouldBe HTTP_CONFLICT
            }
        }
    }

    given("A zaaktype create notification whose zaaktype handler failed for good") {
        val zaaktypeUrl = createFailedNotification()

        `when`("a beheerder has all failed notifications handled again") {
            val response = postEmpty("$ZAC_API_URI/admin/notificaties/mislukt/opnieuw-verwerken", BEHEERDER_1)

            then(
                "the answer counts at least this notification, and the worker runs its failed handler again with a " +
                    "fresh number of attempts"
            ) {
                response.code shouldBe HTTP_OK
                JSONObject(response.bodyAsString).getInt("aantal") shouldBeGreaterThanOrEqual 1
                eventually(30.seconds) {
                    readNotification(zaaktypeUrl) shouldBe listOf("VERWERKT", "1")
                    readHandlers(zaaktypeUrl).single { it[0] == "zaaktype" } shouldBe listOf("zaaktype", "GESLAAGD", "1")
                }
            }
        }
    }

    given(
        "A notification that the worker set to failed for good because one of its handlers has a code that ZAC does " +
            "not know, while that handler is still to be handled"
    ) {
        val zaaktypeUrl = createFailedNotification(
            handlerCode = "fakeRemovedHandler",
            handlerStatus = "TE_VERWERKEN",
            handlerAttempts = 0
        )

        `when`("a beheerder lists the failed notifications") {
            val failedNotifications = listFailedAsBeheerder()

            then("the list holds it, marked as not readable, with the handler code and status as stored") {
                val notification = failedNotifications.single { it.getString("resourceUrl") == zaaktypeUrl }
                notification.getBoolean("isLeesbaar") shouldBe false
                with(notification.getJSONArray("mislukteHandlers").getJSONObject(0)) {
                    getString("naam") shouldBe "fakeRemovedHandler"
                    getString("status") shouldBe "TE_VERWERKEN"
                }
            }
        }

        `when`("a beheerder has it handled again") {
            val response = postEmpty(
                "$ZAC_API_URI/admin/notificaties/${notificationId(zaaktypeUrl)}/opnieuw-verwerken",
                BEHEERDER_1
            )

            then("it is refused with 409 and stays failed for good, because handling it again would fail at once") {
                response.code shouldBe HTTP_CONFLICT
                readNotification(zaaktypeUrl) shouldBe listOf("MISLUKT", "$MAX_ATTEMPTS")
            }
        }
    }

    given(
        "Three notifications that failed for good with the latest last attempts of all failed notifications, the " +
            "middle one with a failed handler whose code ZAC does not know"
    ) {
        val newestZaaktypeUrl = createFailedNotification()
        val unreadableZaaktypeUrl = createFailedNotification(handlerCode = "fakeRemovedHandler")
        val oldestZaaktypeUrl = createFailedNotification()
        listOf(oldestZaaktypeUrl, unreadableZaaktypeUrl, newestZaaktypeUrl).forEachIndexed { index, zaaktypeUrl ->
            setLastAttemptInDays(zaaktypeUrl, index + 1)
        }

        `when`("a beheerder lists the failed notifications one per page") {
            val pages = listOf(0, 1, 2).map { page -> listFailedPageAsBeheerder(page = page, rows = 1) }

            then(
                "each page holds one notification, newest first, the unreadable one between the others, and the total " +
                    "counts every failed notification, not only those of the page"
            ) {
                pages.map { page -> page.results().single().getString("resourceUrl") } shouldBe
                    listOf(newestZaaktypeUrl, unreadableZaaktypeUrl, oldestZaaktypeUrl)
                pages.map { page -> page.results().single().getBoolean("isLeesbaar") } shouldBe listOf(true, false, true)
                pages.forEach { page -> page.getLong("totaal") shouldBe countFailedInDatabase() }
            }
        }

        `when`("a beheerder has all failed notifications handled again") {
            val response = postEmpty("$ZAC_API_URI/admin/notificaties/mislukt/opnieuw-verwerken", BEHEERDER_1)

            then(
                "the readable notifications are handled, and the unreadable one fails again at once while its handler " +
                    "keeps the status and attempts that show why it failed"
            ) {
                response.code shouldBe HTTP_OK
                eventually(30.seconds) {
                    readNotification(newestZaaktypeUrl) shouldBe listOf("VERWERKT", "1")
                    readNotification(oldestZaaktypeUrl) shouldBe listOf("VERWERKT", "1")
                    readNotification(unreadableZaaktypeUrl) shouldBe listOf("MISLUKT", "1")
                }
                val handlers = listFailedAsBeheerder().single { it.getString("resourceUrl") == unreadableZaaktypeUrl }
                    .getJSONArray("mislukteHandlers")
                val removedHandler = (0 until handlers.length()).map { handlers.getJSONObject(it) }
                    .single { it.getString("naam") == "fakeRemovedHandler" }
                with(removedHandler) {
                    getString("status") shouldBe "MISLUKT"
                    getInt("pogingen") shouldBe MAX_ATTEMPTS
                }
            }
        }
    }
})
