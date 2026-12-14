/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.health

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import nl.info.zac.search.IndexingService.Companion.SOLR_CORE
import nl.info.zac.solr.SolrClientFactory
import nl.info.zac.time.ZacTime
import org.apache.solr.client.solrj.SolrClient
import org.apache.solr.client.solrj.SolrServerException
import org.apache.solr.client.solrj.jetty.HttpJettySolrClient
import org.apache.solr.client.solrj.request.SolrPing
import org.apache.solr.client.solrj.response.SolrPingResponse
import org.eclipse.microprofile.health.HealthCheckResponse
import java.time.OffsetDateTime

class SolrReadinessHealthCheckTest : BehaviorSpec({
    lateinit var solrClientFactory: SolrClientFactory
    lateinit var solrClient: SolrClient
    lateinit var solrPing: SolrPing
    lateinit var solrPingResponse: SolrPingResponse

    beforeTest {
        solrClient = mockk<HttpJettySolrClient>(relaxed = true)
        solrClientFactory = mockk<SolrClientFactory> {
            every { createSolrClient(any()) } returns solrClient
        }

        // Initialize the mock SolrPing and mock SolrPingResponse
        mockkConstructor(SolrPing::class)
        solrPingResponse = mockk()
        solrPing = mockk<SolrPing> {
            every { setActionPing() } returns this
            every { process(any()) } returns solrPingResponse
        }
        every { anyConstructed<SolrPing>().setActionPing() } returns solrPing
    }

    afterEach {
        clearAllMocks()
    }

    given("Solr is available and returns status 0") {
        `when`("the health check is called") {
            every { solrPingResponse.status } returns 0
            val response = SolrReadinessHealthCheck(solrClientFactory).call()

            then("the health check should return UP status") {
                response.status shouldBe HealthCheckResponse.Status.UP
                response.name shouldBe "nl.info.zac.health.SolrReadinessHealthCheck"

                with(response.data.get()) {
                    get("core") shouldBe SOLR_CORE
                    get("status") shouldBe 0L
                }
            }
        }
    }

    given("Solr is responding but returns a non-zero status") {
        listOf(1, -1).forEach { status ->
            `when`("the health check is called with non-zero status $status") {
                every { solrPingResponse.status } returns status
                val response = SolrReadinessHealthCheck(solrClientFactory).call()

                then("the health check returns DOWN with the time with the offset of Europe/Amsterdam") {
                    response.status shouldBe HealthCheckResponse.Status.DOWN

                    with(response.data.get()) {
                        get("core") shouldBe SOLR_CORE
                        get("status") shouldBe status
                        get("error") shouldBe "Solr ping returned non-zero status"
                        val time = OffsetDateTime.parse(get("time").toString())
                        time.offset shouldBe ZacTime.ZONE.rules.getOffset(time.toInstant())
                    }
                }
            }
        }
    }

    given("Solr is not available and throws an exception") {
        listOf<Throwable>(
            SolrServerException("Connection refused to Solr server"),
            RuntimeException("Network timeout")
        ).forEach { err ->
            `when`("the health check is called and error ${err.javaClass.simpleName} is thrown") {
                every { solrPingResponse.status } throws err
                val response = SolrReadinessHealthCheck(solrClientFactory).call()

                then("the health check returns DOWN with the error and the time with the offset of Europe/Amsterdam") {
                    response.status shouldBe HealthCheckResponse.Status.DOWN

                    with(response.data.get()) {
                        get("core") shouldBe SOLR_CORE
                        get("error") shouldBe err.message
                        val time = OffsetDateTime.parse(get("time").toString())
                        time.offset shouldBe ZacTime.ZONE.rules.getOffset(time.toInstant())
                        containsKey("status") shouldBe false
                    }
                }
            }
        }
    }
})
