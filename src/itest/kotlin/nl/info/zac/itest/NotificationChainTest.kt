/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.ItestConfiguration.NOTIFICATION_CHAIN_BRONORGANISATIE
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.util.queryZacDatabase
import nl.info.zac.itest.util.todayInUtc
import okhttp3.Headers
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

private const val TABLE = "zaakafhandelcomponent.ontvangen_notificatie"
private const val HANDLER_TABLE = "zaakafhandelcomponent.ontvangen_notificatie_handler"

private data class HandlerRun(val form: String, val handler: String, val status: String, val attempts: Int)

/**
 * The zaak of this spec is indexed while it exists, so it runs isolated from the specs that count search results.
 */
@Isolate
class NotificationChainTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()

    fun createZaakInOpenZaak(): UUID {
        val zaaktypeUrl = itestHttpClient.performZgwApiGetRequest(
            url = "$OPEN_ZAAK_EXTERNAL_URI/catalogi/api/v1/zaaktypen/$ZAAKTYPE_CMMN_TEST_3_UUID"
        ).let { JSONObject(it.bodyAsString).getString("url") }
        val response = itestHttpClient.performZgwApiPostRequest(
            url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaken",
            requestBodyAsString = JSONObject(
                mapOf(
                    "bronorganisatie" to NOTIFICATION_CHAIN_BRONORGANISATIE,
                    "verantwoordelijkeOrganisatie" to NOTIFICATION_CHAIN_BRONORGANISATIE,
                    "zaaktype" to zaaktypeUrl,
                    "startdatum" to todayInUtc().toString()
                )
            ).toString(),
            headers = Headers.headersOf(
                "Content-Type",
                "application/json",
                "Accept-Crs",
                "EPSG:4326",
                "Content-Crs",
                "EPSG:4326"
            )
        )
        response.code shouldBe HTTP_CREATED
        return UUID.fromString(JSONObject(response.bodyAsString).getString("uuid"))
    }

    fun deleteZaakInOpenZaak(zaakUuid: UUID) {
        itestHttpClient.performZgwApiDeleteRequest(
            url = "$OPEN_ZAAK_EXTERNAL_URI/zaken/api/v1/zaken/$zaakUuid"
        ).code shouldBe HTTP_NO_CONTENT
    }

    fun readDeliveries(zaakUuid: UUID, actie: String) =
        queryZacDatabase(
            "SELECT vorm, status FROM $TABLE WHERE resource_url LIKE '%/$zaakUuid' AND actie = '$actie' " +
                "ORDER BY id_ontvangen_notificatie"
        ).map { line -> line.split("|").map { it.trim() } }

    fun readHandlerRuns(zaakUuid: UUID, actie: String) =
        queryZacDatabase(
            "SELECT notification.vorm, handler.handler, handler.status, handler.pogingen FROM $HANDLER_TABLE handler " +
                "JOIN $TABLE notification USING (id_ontvangen_notificatie) " +
                "WHERE notification.resource_url LIKE '%/$zaakUuid' AND notification.actie = '$actie'"
        ).map { line -> line.split("|").map { it.trim() } }
            .map { columns ->
                HandlerRun(
                    form = columns[0],
                    handler = columns[1],
                    status = columns[2],
                    attempts = columns.last().toInt()
                )
            }

    suspend fun awaitBothDeliveriesHandled(zaakUuid: UUID, actie: String) = eventually(2.minutes) {
        val deliveries = readDeliveries(zaakUuid, actie)
        deliveries.map { it[0] } shouldContainExactlyInAnyOrder listOf("KLASSIEK", "CLOUDEVENT")
        deliveries.map { it[1] } shouldContainExactlyInAnyOrder listOf("VERWERKT", "TWEELING")
    }

    fun handledForm(zaakUuid: UUID, actie: String) =
        readDeliveries(zaakUuid, actie).single { it[1] == "VERWERKT" }[0]

    given("Open Notificaties sends ZAC each change of a zaak as a classic notification and as a CloudEvent") {
        val zaakUuid = createZaakInOpenZaak()

        `when`("Open Zaak notifies that the zaak was created") {
            then("ZAC stores both deliveries, handles the first and marks the other as its twin") {
                awaitBothDeliveriesHandled(zaakUuid, "CREATE")
            }

            then("each handler ran once, for the delivery that was handled") {
                val handlerRuns = readHandlerRuns(zaakUuid, "CREATE")
                handlerRuns.shouldNotBeEmpty()
                handlerRuns.map { it.form }.toSet() shouldBe setOf(handledForm(zaakUuid, "CREATE"))
                handlerRuns.map { it.status to it.attempts }.toSet() shouldBe setOf("GESLAAGD" to 1)
                handlerRuns.map { it.handler }.toSet() shouldHaveSize handlerRuns.size
            }
        }

        `when`("the zaak is deleted in Open Zaak") {
            deleteZaakInOpenZaak(zaakUuid)

            then("ZAC handles the destroy once, so the zaak leaves the search index once") {
                awaitBothDeliveriesHandled(zaakUuid, "DELETE")
                readHandlerRuns(zaakUuid, "DELETE").filter { it.handler == "indexing" }
                    .map { it.status to it.attempts } shouldBe listOf("GESLAAGD" to 1)
            }
        }
    }
})
