/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import jakarta.json.Json
import jakarta.json.JsonObject
import jakarta.ws.rs.core.Response
import java.io.StringReader

class NotificationProblemsTest : BehaviorSpec({
    fun Response.problem(): JsonObject = Json.createReader(StringReader(entity as String)).use { it.readObject() }

    given("two invalid params") {
        val invalidParams = listOf(
            InvalidParam("kanaal", InvalidParamCode.REQUIRED, "This field is required."),
            InvalidParam("aanmaakdatum", InvalidParamCode.INVALID, "fakeReason")
        )

        `when`("the problem of an invalid notification is built") {
            val response = NotificationProblems.invalid(invalidParams)

            then("it is a 400 ValidatieFout as problem+json that names each invalid param under invalid-params") {
                response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                response.mediaType.toString() shouldBe "application/problem+json"
                with(response.problem()) {
                    getString("code") shouldBe "invalid"
                    getInt("status") shouldBe 400
                    getString("instance") shouldStartWith "urn:uuid:"
                    getJsonArray("invalid-params").map { it.asJsonObject() }.map {
                        Triple(it.getString("name"), it.getString("code"), it.getString("reason"))
                    } shouldBe listOf(
                        Triple("kanaal", "required", "This field is required."),
                        Triple("aanmaakdatum", "invalid", "fakeReason")
                    )
                }
            }
        }
    }

    given("a request that ZAC refuses or cannot store") {
        `when`("the problem of a request without a valid Authorization header is built") {
            val response = NotificationProblems.forbidden()

            then("it is a 403 Fout as problem+json with code permission_denied") {
                response.status shouldBe Response.Status.FORBIDDEN.statusCode
                response.mediaType.toString() shouldBe "application/problem+json"
                response.problem().getString("code") shouldBe "permission_denied"
                response.problem().getInt("status") shouldBe 403
                response.problem().getString("instance") shouldStartWith "urn:uuid:"
            }
        }

        `when`("the problem of a body with a content type other than JSON is built") {
            val response = NotificationProblems.unsupportedMediaType()

            then("it is a 415 Fout as problem+json with code unsupported_media_type") {
                response.status shouldBe Response.Status.UNSUPPORTED_MEDIA_TYPE.statusCode
                response.mediaType.toString() shouldBe "application/problem+json"
                response.problem().getString("code") shouldBe "unsupported_media_type"
            }
        }

        `when`("the problem of a notification that could not be stored is built") {
            val response = NotificationProblems.serverError()

            then("it is a 500 Fout as problem+json with code error") {
                response.status shouldBe Response.Status.INTERNAL_SERVER_ERROR.statusCode
                response.mediaType.toString() shouldBe "application/problem+json"
                response.problem().getString("code") shouldBe "error"
            }
        }
    }
})
