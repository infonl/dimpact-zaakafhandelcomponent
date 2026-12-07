/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import okhttp3.Headers
import java.net.HttpURLConnection.HTTP_FORBIDDEN

class SignaleringRestServiceGroupInstellingenAuthorisationTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val groupInstellingenUrl = "$ZAC_API_URI/signaleringen/group/${GROUP_BEHANDELAARS_TEST_1.name}/instellingen"

    given("A logged-in behandelaar, who may not manage ZAC") {
        `when`("the signalering instellingen of a group are requested") {
            val response = itestHttpClient.performGetRequest(url = groupInstellingenUrl, testUser = BEHANDELAAR_1)

            then("the request is refused") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }

        `when`("a signalering instelling of a group is changed") {
            val response = itestHttpClient.performPutRequest(
                url = groupInstellingenUrl,
                headers = Headers.headersOf("Content-Type", "application/json"),
                requestBodyAsString = """{"isMailEnabled":true,"subjecttype":"ZAAK","type":"ZAAK_OP_NAAM"}""",
                testUser = BEHANDELAAR_1
            )

            then("the request is refused") {
                response.code shouldBe HTTP_FORBIDDEN
            }
        }
    }
})
