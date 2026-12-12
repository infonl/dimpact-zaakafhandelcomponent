/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_UNSUPPORTED_TYPE
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Tests the contract of the notification endpoint: the consumer OAS of the Notificaties API.
 */
class NotificationTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()

    given("A fake notifications payload without authentication header") {
        `when`("the notificaties endpoint is called") {
            val response = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/notificaties",
                headers = Headers.headersOf("Content-Type", "application/json"),
                requestBodyAsString = JSONObject(
                    mapOf(
                        "fake" to "fake"
                    )
                ).toString()
            )
            then("the response is forbidden, as a Fout problem with the API-version header of the consumer OAS") {
                response.code shouldBe HTTP_FORBIDDEN
                response.headers["Content-Type"] shouldBe "application/problem+json"
                response.headers["API-version"] shouldBe "1.0.0"
                JSONObject(response.bodyAsString).getString("code") shouldBe "permission_denied"
            }
        }
    }

    given(
        "An invalid notifications payload"
    ) {
        `when`(
            """the notificaties endpoint is called with a 'create zaaktype' payload with a 
                    fake resourceUrl that does not start with the 'ZGW_API_CLIENT_MP_REST_URL' environment variable"""
        ) {
            val response = itestHttpClient.performJSONPostRequest(
                url = "${ZAC_API_URI}/notificaties",
                headers = Headers.headersOf(
                    "Content-Type",
                    "application/json",
                    // this test simulates that Open Notificaties sends the request to ZAC
                    // using the secret API key that is configured in ZAC
                    "Authorization",
                    OPEN_NOTIFICATIONS_API_SECRET_KEY
                ),
                requestBodyAsString = JSONObject(
                    mapOf(
                        "kanaal" to "zaaktypen",
                        "resource" to "zaaktype",
                        "resourceUrl" to "https://example.com/fakeResourceUrl",
                        "hoofdObject" to "https://example.com/fakeResourceUrl",
                        "actie" to "create",
                        "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
                    )
                ).toString()
            )

            then("the response is 'no content' with the API-version header of the consumer OAS") {
                response.code shouldBe HTTP_NO_CONTENT
                response.headers["API-version"] shouldBe "1.0.0"
            }
        }
    }

    given("A notifications payload without a resourceUrl") {
        `when`("the notificaties endpoint is called") {
            val response = itestHttpClient.performJSONPostRequest(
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
                        "resource" to "zaak",
                        "hoofdObject" to "https://example.com/fakeZaak",
                        "actie" to "update",
                        "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
                    )
                ).toString()
            )

            then("the response is a ValidatieFout that names resourceUrl, with the API-version header") {
                response.code shouldBe HTTP_BAD_REQUEST
                response.headers["Content-Type"] shouldBe "application/problem+json"
                response.headers["API-version"] shouldBe "1.0.0"
                val invalidParam = JSONObject(response.bodyAsString).getJSONArray("invalid-params").getJSONObject(0)
                invalidParam.getString("name") shouldBe "resourceUrl"
                invalidParam.getString("code") shouldBe "required"
            }
        }
    }

    given("A notifications payload posted as plain text") {
        `when`("the notificaties endpoint is called") {
            val response = itestHttpClient.performPostRequest(
                url = "$ZAC_API_URI/notificaties",
                headers = Headers.headersOf("Authorization", OPEN_NOTIFICATIONS_API_SECRET_KEY),
                requestBody = "fakeText".toRequestBody("text/plain".toMediaType())
            )

            then("the response is 415 as a Fout problem with the API-version header") {
                response.code shouldBe HTTP_UNSUPPORTED_TYPE
                response.headers["Content-Type"] shouldBe "application/problem+json"
                response.headers["API-version"] shouldBe "1.0.0"
            }
        }
    }
})
