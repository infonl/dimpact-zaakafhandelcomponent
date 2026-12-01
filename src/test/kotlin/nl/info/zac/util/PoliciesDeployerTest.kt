/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.checkUnnecessaryStub
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.ws.rs.ProcessingException
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.Response
import nl.info.client.opa.OpaAdminClient
import nl.info.zac.log.captureLogTexts
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PoliciesDeployerTest : BehaviorSpec({
    val opaAdminClient = mockk<OpaAdminClient>()
    val policiesDeployer = PoliciesDeployer(opaAdminClient)

    afterEach {
        checkUnnecessaryStub()
    }

    context("Deploying the policies on startup") {
        given("the policies that the policies file lists") {
            val moduleIds = mutableListOf<String>()
            val policies = mutableListOf<String>()
            val policyUpdateResponse = mockk<Response>(relaxed = true)
            every { opaAdminClient.policyUpdate(capture(moduleIds), capture(policies)) } returns policyUpdateResponse

            `when`("the application starts") {
                val policiesStatusBeforeStartup = policiesDeployer.policiesStatus()
                policiesDeployer.onStartup(Any())

                then("each policy is deployed with its file name without extension as module id") {
                    moduleIds shouldBe listOf(
                        "rollen",
                        "zaak-rechten",
                        "taak-rechten",
                        "document-rechten",
                        "werklijst-rechten",
                        "notitie-rechten",
                        "overige-rechten",
                        "brp-rechten",
                        "screen-event-ontvangers"
                    )
                }

                and("the content of the policy file is deployed") {
                    policies.first() shouldContain "package net.atos.zac.rol"
                }

                and("each response of OPA is closed, so that the deployment does not use up the connections to OPA") {
                    verify(exactly = 9) { policyUpdateResponse.close() }
                }

                and("the policies count as deployed only once they are") {
                    policiesStatusBeforeStartup shouldBe PoliciesDeployer.PoliciesStatus.NotChecked
                    policiesDeployer.policiesStatus() shouldBe PoliciesDeployer.PoliciesStatus.Deployed
                }
            }
        }
    }

    context("Checking that OPA still has the policies") {
        given("OPA that lost the policies, because its container restarted") {
            clearMocks(opaAdminClient)
            val moduleIds = mutableListOf<String>()
            every { opaAdminClient.policyRead("screen-event-ontvangers") } throws
                WebApplicationException(Response.status(Response.Status.NOT_FOUND).build())
            every { opaAdminClient.policyUpdate(capture(moduleIds), any()) } returns Response.ok().build()

            `when`("the periodic check runs") {
                policiesDeployer.redeployWhenMissing()

                then("every policy is deployed again") {
                    moduleIds.size shouldBe 9
                    moduleIds.last() shouldBe "screen-event-ontvangers"
                }

                then("the policies count as deployed") {
                    policiesDeployer.policiesStatus() shouldBe PoliciesDeployer.PoliciesStatus.Deployed
                }
            }
        }

        given("OPA that has the policies") {
            clearMocks(opaAdminClient)
            val policyResponse = mockk<Response>(relaxed = true)
            every { policyResponse.status } returns Response.Status.OK.statusCode
            every { opaAdminClient.policyRead("screen-event-ontvangers") } returns policyResponse

            `when`("the periodic check runs") {
                policiesDeployer.redeployWhenMissing()

                then("no policy is deployed") {
                    verify(exactly = 0) { opaAdminClient.policyUpdate(any(), any()) }
                }

                then("the response of OPA is closed, so that the periodic check does not use up the connections to OPA") {
                    verify { policyResponse.close() }
                }
            }
        }

        given("OPA that cannot be reached") {
            clearMocks(opaAdminClient)
            every { opaAdminClient.policyRead("screen-event-ontvangers") } throws
                ProcessingException("fakeConnectionRefused")

            `when`("the periodic check runs") {
                val logRecords = captureLogTexts(PoliciesDeployer::class) { policiesDeployer.redeployWhenMissing() }

                then("the failure is logged instead of thrown, so that the later checks still run") {
                    logRecords.single().message shouldBe
                        "Deploying the policies to OPA again failed; the next check tries again"
                }

                then("OPA counts as unreachable with the error") {
                    policiesDeployer.policiesStatus() shouldBe
                        PoliciesDeployer.PoliciesStatus.Unreachable("fakeConnectionRefused")
                }
            }
        }
    }

    context("Redeploying the policies because an OPA call reported a rule that is not configured") {
        given("several requests that find a rule missing at the same moment") {
            clearMocks(opaAdminClient)
            val requestingPoliciesDeployer = PoliciesDeployer(opaAdminClient).apply {
                nanoTime = { 0L }
                start()
            }
            val isDeployed = CountDownLatch(9)
            every { opaAdminClient.policyUpdate(any(), any()) } answers {
                isDeployed.countDown()
                Response.ok().build()
            }

            `when`("each of them requests a redeploy") {
                repeat(3) { requestingPoliciesDeployer.requestRedeploy() }
                isDeployed.await(5, TimeUnit.SECONDS)
                requestingPoliciesDeployer.stop()

                then("the policies are deployed once") {
                    verify(exactly = 9) { opaAdminClient.policyUpdate(any(), any()) }
                }
            }
        }
    }
})
