/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.ItestConfiguration.ZAC_BASE_URI
import okhttp3.Headers
import java.net.HttpURLConnection.HTTP_MOVED_TEMP
import java.net.HttpURLConnection.HTTP_OK

private val SECURITY_HEADERS = mapOf(
    "Content-Security-Policy" to "default-src 'self'; script-src 'self' 'unsafe-eval'; " +
        "style-src 'self' 'unsafe-inline'; img-src 'self' data: blob: https://service.pdok.nl; " +
        "font-src 'self' data:; connect-src 'self' https://api.pdok.nl https://service.pdok.nl; " +
        "object-src 'self'; frame-src 'self' blob:; frame-ancestors 'self'; base-uri 'self'; form-action 'self'",
    "X-Frame-Options" to "SAMEORIGIN",
    "X-Content-Type-Options" to "nosniff",
    "Referrer-Policy" to "same-origin",
    "Strict-Transport-Security" to "max-age=31536000",
    "Permissions-Policy" to "autoplay=(), camera=(), geolocation=(), microphone=(), payment=(), usb=()",
    "X-XSS-Protection" to "0",
    "Cross-Origin-Opener-Policy" to "same-origin",
    "Cross-Origin-Resource-Policy" to "same-origin",
    "X-Permitted-Cross-Domain-Policies" to "none"
)

private fun Headers.shouldContainEachSecurityHeaderOnce() = assertSoftly {
    SECURITY_HEADERS.forEach { (name, value) -> values(name) shouldBe listOf(value) }
}

class SecurityHeadersTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()

    given("a logged-in user") {
        `when`("the user requests the start page") {
            val response = itestHttpClient.performGetRequest("$ZAC_BASE_URI/", testUser = BEHEERDER_1)

            then("ZAC sends each security header once") {
                response.code shouldBe HTTP_OK
                response.headers.shouldContainEachSecurityHeaderOnce()
            }
        }

        `when`("the user calls a REST endpoint") {
            val response = itestHttpClient.performGetRequest(
                "$ZAC_BASE_URI/rest/identity/loggedInUser",
                testUser = BEHEERDER_1
            )

            then("ZAC sends each security header once") {
                response.code shouldBe HTTP_OK
                response.headers.shouldContainEachSecurityHeaderOnce()
            }
        }
    }

    given("a user who is not logged in") {
        `when`("the user requests the start page") {
            val response = itestHttpClient.performGetRequest("$ZAC_BASE_URI/")

            then("the redirect to the login page that the OIDC client writes has each security header once") {
                response.code shouldBe HTTP_MOVED_TEMP
                response.headers.shouldContainEachSecurityHeaderOnce()
            }
        }
    }
})
