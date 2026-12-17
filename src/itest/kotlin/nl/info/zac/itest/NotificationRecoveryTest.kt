/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.ItestKindStack
import nl.info.zac.itest.util.queryZacDatabase
import okhttp3.Headers
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val TABLE = "zaakafhandelcomponent.ontvangen_notificatie"
private const val HANDLER_TABLE = "zaakafhandelcomponent.ontvangen_notificatie_handler"
private const val SOLR_DEPLOYMENT = "solr"

/**
 * Stops Solr for a while, so it runs isolated from the specs that run concurrently.
 */
@Isolate
class NotificationRecoveryTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()

    fun zaakDestroyNotification(zaakUrl: String) = JSONObject(
        mapOf(
            "kanaal" to "zaken",
            "resource" to "zaak",
            "resourceUrl" to zaakUrl,
            "hoofdObject" to zaakUrl,
            "actie" to "destroy",
            "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
        )
    ).toString()

    fun readNotification(zaakUrl: String) =
        queryZacDatabase("SELECT status, pogingen FROM $TABLE WHERE resource_url = '$zaakUrl'")
            .map { line -> line.split("|").map { it.trim() } }

    fun readHandler(zaakUrl: String, handler: String) =
        queryZacDatabase(
            "SELECT handler.status, handler.pogingen FROM $HANDLER_TABLE handler " +
                "JOIN $TABLE notification USING (id_ontvangen_notificatie) " +
                "WHERE notification.resource_url = '$zaakUrl' AND handler.handler = '$handler'"
        ).single().split("|").map { it.trim() }

    given("A zaak destroy notification that arrives while Solr is not available") {
        val zaakUrl = "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/${UUID.randomUUID()}"
        ItestKindStack.scaleDeployment(SOLR_DEPLOYMENT, 0)
        try {
            val response = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/notificaties",
                headers = Headers.headersOf(
                    "Content-Type",
                    "application/json",
                    "Authorization",
                    OPEN_NOTIFICATIONS_API_SECRET_KEY
                ),
                requestBodyAsString = zaakDestroyNotification(zaakUrl)
            )

            `when`("ZAC handles it") {
                then("it is acknowledged, and the indexing handler fails while Flowable waits for it") {
                    response.code shouldBe HTTP_NO_CONTENT
                    eventually(1.minutes) {
                        readHandler(zaakUrl, "indexing") shouldBe listOf("MISLUKT", "1")
                    }
                    readHandler(zaakUrl, "flowable-process-data")[0] shouldBe "TE_VERWERKEN"
                    readNotification(zaakUrl) shouldBe listOf(listOf("TE_VERWERKEN", "1"))
                }
            }
        } finally {
            ItestKindStack.scaleDeployment(SOLR_DEPLOYMENT, 1)
        }

        `when`("Solr is available again") {
            then("a later attempt handles the indexing handler and then the handler that waited for it, once") {
                eventually(3.minutes) {
                    readNotification(zaakUrl).single()[0] shouldBe "VERWERKT"
                }
                readHandler(zaakUrl, "indexing")[0] shouldBe "GESLAAGD"
                readHandler(zaakUrl, "flowable-process-data") shouldBe listOf("GESLAAGD", "1")
            }
        }
    }

    given("A notification that a ZAC that stopped had stored and claimed, but not handled") {
        val zaakUrl = "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/${UUID.randomUUID()}"
        queryZacDatabase(
            """
            WITH stored AS (
                INSERT INTO $TABLE (bron, bericht_id, vorm, wijzigingssleutel, kanaal, hoofd_object, resource,
                                    resource_url, actie, aanmaakdatum, status, vergrendeld_tot)
                VALUES ('urn:zac:notificaties:klassiek', '${UUID.randomUUID()}', 'KLASSIEK', repeat('0', 64), 'ZAKEN',
                        '$zaakUrl', 'ZAAK', '$zaakUrl', 'DELETE', now(), 'TE_VERWERKEN', now() - interval '1 minute')
                RETURNING id_ontvangen_notificatie
            )
            INSERT INTO $HANDLER_TABLE (id_ontvangen_notificatie, handler, status)
            SELECT id_ontvangen_notificatie, 'indexing', 'TE_VERWERKEN' FROM stored
            """.trimIndent().replace("\n", " ")
        )

        `when`("the lease of that ZAC has expired") {
            then("ZAC handles the notification") {
                eventually(30.seconds) {
                    readNotification(zaakUrl) shouldBe listOf(listOf("VERWERKT", "1"))
                }
                readHandler(zaakUrl, "indexing") shouldBe listOf("GESLAAGD", "1")
            }
        }
    }
})
