/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.buildHeaders
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAC_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAC_MANAGEMENT_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.config.USER_WITHOUT_ANY_ROLE
import nl.info.zac.itest.config.USER_WITHOUT_READ_ROLE
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_MOVED_TEMP
import java.net.HttpURLConnection.HTTP_OK

class AppContainerTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()

    given("ZAC Docker container and all related Docker containers are running") {
        `when`("the liveness endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_MANAGEMENT_URI/health/live"
            )
            logger.info {
                """
                |GET $ZAC_MANAGEMENT_URI/health/live
                |Response:
                | Code: ${response.code}
                | Body: ${response.bodyAsString}
                """.trimMargin()
            }
            then("it should return 200 OK with UP status") {
                response.code shouldBe HTTP_OK

                val healthResponse = JSONObject(response.bodyAsString)
                healthResponse.getString("status") shouldBe "UP"

                // Should contain our LivenessHealthCheck
                val checks = healthResponse.getJSONArray("checks")
                checks.length() shouldBeGreaterThan 0
                val livenessCheck = checks.getJSONObject(0)
                livenessCheck.getString("name") shouldBe "nl.info.zac.health.LivenessHealthCheck"
                livenessCheck.getString("status") shouldBe "UP"
            }
        }

        `when`("the readiness endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_MANAGEMENT_URI/health/ready"
            )
            logger.info {
                """
                |GET $ZAC_MANAGEMENT_URI/health/ready
                |Response:
                | Code: ${response.code}
                | Body: ${response.bodyAsString}
                """.trimMargin()
            }
            then("the response should be ok with UP status") { response.code shouldBe HTTP_OK }
            val healthResponse = JSONObject(response.bodyAsString)
            and("the response should report status UP") { healthResponse.getString("status") shouldBe "UP" }

            and("the response should report all checks status UP") {
                val checks = healthResponse.getJSONArray("checks")

                checks.length() shouldBeGreaterThan 0
                // Check that all readiness checks are UP
                for (i in 0 until checks.length()) {
                    val check = checks.getJSONObject(i)
                    check.getString("status") shouldBe "UP"
                }
            }

            and("it should include OpenZaak readiness check") {
                val checks = healthResponse.getJSONArray("checks")

                var isOpenZaakCheckFound = false
                for (i in 0 until checks.length()) {
                    val check = checks.getJSONObject(i)
                    if (check.getString("name") == "nl.info.zac.health.OpenZaakReadinessHealthCheck") {
                        isOpenZaakCheckFound = true
                        check.getString("status") shouldBe "UP"
                        break
                    }
                }
                isOpenZaakCheckFound shouldBe true
            }

            and("it should include Solr readiness check") {
                val checks = healthResponse.getJSONArray("checks")

                var isSolrCheckFound = false
                for (i in 0 until checks.length()) {
                    val check = checks.getJSONObject(i)
                    if (check.getString("name") == "nl.info.zac.health.SolrReadinessHealthCheck") {
                        isSolrCheckFound = true
                        check.getString("status") shouldBe "UP"

                        // Check that Solr-specific data is included
                        val data = check.optJSONObject("data")
                        if (data != null) {
                            data.getString("core") shouldBe "zac"
                            data.getInt("status") shouldBe 0
                        }
                        break
                    }
                }
                isSolrCheckFound shouldBe true
            }

            and("it should include PABC readiness check") {
                val checks = healthResponse.getJSONArray("checks")

                var isOpenZaakCheckFound = false
                for (i in 0 until checks.length()) {
                    val check = checks.getJSONObject(i)
                    if (check.getString("name") == "nl.info.zac.health.PabcReadinessHealthCheck") {
                        isOpenZaakCheckFound = true
                        check.getString("status") shouldBe "UP"
                        break
                    }
                }
                isOpenZaakCheckFound shouldBe true
            }
        }

        `when`("the generic health endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_MANAGEMENT_URI/health"
            )
            logger.info {
                """
                |GET $ZAC_MANAGEMENT_URI/health
                |Response:
                | Code: ${response.code}
                | Body: ${response.bodyAsString}
                """.trimMargin()
            }
            then("the response should be ok with UP status") { response.code shouldBe HTTP_OK }

            val healthResponse = JSONObject(response.bodyAsString)
            and("the response should report status UP") { healthResponse.getString("status") shouldBe "UP" }

            and("the response should contain all health checks information") {
                val checks = healthResponse.getJSONArray("checks")

                checks.length() shouldBeGreaterThan 0
                // Verify all checks are UP
                for (i in 0 until checks.length()) {
                    val check = checks.getJSONObject(i)
                    check.getString("status") shouldBe "UP"
                }
            }
            and("it should include all expected health check classes") {
                val checks = healthResponse.getJSONArray("checks")

                val checkNames = mutableSetOf<String>()
                for (i in 0 until checks.length()) {
                    checkNames.add(checks.getJSONObject(i).getString("name"))
                }

                checkNames shouldContain "nl.info.zac.health.LivenessHealthCheck"
                checkNames shouldContain "nl.info.zac.health.OpenZaakReadinessHealthCheck"
                checkNames shouldContain "nl.info.zac.health.SolrReadinessHealthCheck"
                checkNames shouldContain "nl.info.zac.health.OpaReadinessHealthCheck"
            }
        }

        `when`("the metrics endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_MANAGEMENT_URI/metrics"
            )
            then("the response should be ok and the the uptime var should be present") {
                response.code shouldBe HTTP_OK
                with(response.bodyAsString) {
                    contains("base_jvm_uptime_seconds").shouldBe(true)
                }
            }
        }
        `when`("/admin is requested for a user who has the 'beheerder' role") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_BASE_URI/admin",
                testUser = BEHEERDER_1
            )
            then("the response should be ok") {
                response.code shouldBe HTTP_OK
            }
        }
        `when`("/admin is requested for a user who does not have the 'beheerder' role") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_BASE_URI/admin",
                testUser = BEHANDELAAR_1
            )
            then(
                "the response is forbidden and shows the generic no-permission page, with a home button " +
                    "and without a log-out button"
            ) {
                response.code shouldBe HTTP_FORBIDDEN
                with(response.bodyAsString) {
                    shouldContain("U heeft geen toestemming om deze pagina te bekijken.")
                    shouldContain("class=\"home-button\"")
                    shouldNotContain("/sign-out")
                }
            }
        }
        listOf("/documenten/inbox", "/productaanvragen/inbox").forEach { path ->
            `when`("$path is requested for a user who has the 'coordinator' role") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_BASE_URI$path",
                    testUser = COORDINATOR_1
                )
                then("the response should be ok") {
                    response.code shouldBe HTTP_OK
                }
            }
            `when`("$path is requested for a user who has the 'behandelaar' role but not the 'inbox' right") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_BASE_URI$path",
                    testUser = BEHANDELAAR_1
                )
                then("the response is forbidden and shows the generic no-permission page with a home button") {
                    response.code shouldBe HTTP_FORBIDDEN
                    with(response.bodyAsString) {
                        shouldContain("U heeft geen toestemming om deze pagina te bekijken.")
                        shouldContain("class=\"home-button\"")
                    }
                }
            }
        }
        listOf("/%61dmin", "/admin;view=list", "/%64ocumenten/inbox", "/documenten/inbox;view=list").forEach { path ->
            `when`("$path is requested for a user who has the 'behandelaar' role but not the right for that page") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_BASE_URI$path",
                    testUser = BEHANDELAAR_1
                )
                then("the response is forbidden and shows the generic no-permission page with a home button") {
                    response.code shouldBe HTTP_FORBIDDEN
                    with(response.bodyAsString) {
                        shouldContain("U heeft geen toestemming om deze pagina te bekijken.")
                        shouldContain("class=\"home-button\"")
                    }
                }
            }
        }
        `when`("/zaken/create is requested for a user who has the 'behandelaar' role") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_BASE_URI/zaken/create",
                testUser = BEHANDELAAR_1
            )
            then("the response should be ok") {
                response.code shouldBe HTTP_OK
            }
        }
        `when`("/zaken/create is requested for a user who has only the 'raadpleger' role") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_BASE_URI/zaken/create",
                testUser = RAADPLEGER_1
            )
            then("the response is forbidden and shows the generic no-permission page with a home button") {
                response.code shouldBe HTTP_FORBIDDEN
                with(response.bodyAsString) {
                    shouldContain("U heeft geen toestemming om deze pagina te bekijken.")
                    shouldContain("class=\"home-button\"")
                }
            }
        }
    }

    given("A logged-in user who does not have any of the ZAC application roles") {
        `when`("The ZAC base URI is requested") {
            val response = itestHttpClient.performGetRequest(
                url = ZAC_BASE_URI,
                testUser = USER_WITHOUT_ANY_ROLE
            )
            then("the response is forbidden and shows the no-read-role page") {
                response.code shouldBe HTTP_FORBIDDEN
                response.bodyAsString shouldContain "basisrol nodig om deze applicatie te kunnen"
            }
        }

        `when`("The ZAC logout URI is requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_BASE_URI/sign-out",
                testUser = USER_WITHOUT_ANY_ROLE
            )
            then("the response should redirect to the ZAC root") {
                response.code shouldBe HTTP_MOVED_TEMP
                response.headers["Location"] shouldBe "$ZAC_BASE_URI/"
            }
        }
    }

    given(
        "A logged-in user who only has ZAC application roles without read rights: brp_zoeken and " +
            "zaakspecifiek_geautoriseerd"
    ) {
        `when`("The ZAC base URI is requested") {
            val response = itestHttpClient.performGetRequest(
                url = ZAC_BASE_URI,
                testUser = USER_WITHOUT_READ_ROLE
            )
            then(
                "the response is forbidden and shows the no-read-role page instead of the ZAC app, with a log-out " +
                    "button and without a home button"
            ) {
                response.code shouldBe HTTP_FORBIDDEN
                with(response.bodyAsString) {
                    shouldContain("basisrol nodig om deze applicatie te kunnen")
                    shouldContain("href=\"/sign-out\"")
                    shouldNotContain("home-button")
                }
            }
        }

        `when`("A ZAC REST endpoint is requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/identity/loggedInUser",
                testUser = USER_WITHOUT_READ_ROLE
            )
            then("the response is forbidden") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("The server error texts that the error pages show are requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/referentietabellen/server-error-text",
                testUser = USER_WITHOUT_READ_ROLE
            )
            then("the response is ok, so the no-read-role page can show them") {
                response.code shouldBe HTTP_OK
            }
        }

        `when`("The ZAC logout URI is requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_BASE_URI/sign-out",
                testUser = USER_WITHOUT_READ_ROLE
            )
            then("the response should redirect to the ZAC root") {
                response.code shouldBe HTTP_MOVED_TEMP
                response.headers["Location"] shouldBe "$ZAC_BASE_URI/"
            }
        }
    }

    given("An OIDC callback URL of a login attempt that is no longer in progress") {
        val callbackUrl = "$ZAC_BASE_URI/documenten/inbox?state=fakeState&session_state=fakeSessionState&code=fakeCode"

        `when`("the callback URL is requested without a state cookie") {
            val response = itestHttpClient.performGetRequest(url = callbackUrl)

            then("the response redirects to the same page without the OIDC parameters, so that a new login starts") {
                response.code shouldBe HTTP_MOVED_TEMP
                response.headers["Location"] shouldBe "/documenten/inbox"
            }
        }

        `when`("the callback URL is requested with the state cookie of another login attempt") {
            val response = itestHttpClient.performGetRequest(
                url = callbackUrl,
                headers = buildHeaders(acceptType = null).newBuilder()
                    .add("Cookie", "OAuth_Token_Request_State=fakeOtherState")
                    .build()
            )

            then("the response redirects to the same page without the OIDC parameters, so that a new login starts") {
                response.code shouldBe HTTP_MOVED_TEMP
                response.headers["Location"] shouldBe "/documenten/inbox"
            }
        }

        `when`("the callback URL is requested with the state cookie of the same login attempt") {
            val response = itestHttpClient.performGetRequest(
                url = callbackUrl,
                headers = buildHeaders(acceptType = null).newBuilder()
                    .add("Cookie", "OAuth_Token_Request_State=fakeState")
                    .build()
            )

            then(
                "the request is not redirected to itself but handled as an OIDC callback, which is forbidden " +
                    "because the code is not valid"
            ) {
                response.code shouldBe HTTP_FORBIDDEN
                response.headers["Location"] shouldBe null
            }
        }

        `when`("the callback URL with a path that starts with two slashes is requested without a state cookie") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_BASE_URI//attacker.example/documenten/inbox?state=fakeState&code=fakeCode"
            )

            then(
                "the response is a bad request and does not redirect to the path, because a browser would open " +
                    "that path on another host"
            ) {
                response.code shouldBe HTTP_BAD_REQUEST
                response.headers["Location"] shouldBe null
            }
        }
    }

    given("An authenticated user with ZAC application roles") {
        `when`("the ZAC logout URI is requested") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_BASE_URI/sign-out",
                testUser = BEHANDELAAR_1
            )
            then("the response should redirect to the ZAC root and not to the Keycloak logout page") {
                response.code shouldBe HTTP_MOVED_TEMP
                response.headers["Location"] shouldBe "$ZAC_BASE_URI/"
            }
        }
    }
})
