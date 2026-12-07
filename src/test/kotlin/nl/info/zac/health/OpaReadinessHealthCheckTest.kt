/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.health

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import nl.info.zac.util.PoliciesDeployer
import nl.info.zac.util.PoliciesDeployer.PoliciesStatus
import org.eclipse.microprofile.health.HealthCheckResponse

class OpaReadinessHealthCheckTest : BehaviorSpec({
    val policiesDeployer = mockk<PoliciesDeployer>()
    val opaReadinessHealthCheck = OpaReadinessHealthCheck(policiesDeployer)

    afterEach {
        checkUnnecessaryStub()
    }

    given("OPA that has the policies of ZAC") {
        every { policiesDeployer.policiesStatus() } returns PoliciesStatus.Deployed

        `when`("the health check is called") {
            val healthCheckResponse = opaReadinessHealthCheck.call()

            then("ZAC is ready") {
                healthCheckResponse.status shouldBe HealthCheckResponse.Status.UP
                healthCheckResponse.name shouldBe "nl.info.zac.health.OpaReadinessHealthCheck"
            }

            then("OPA is not called, so that a probe never waits for an OPA that hangs") {
                verify(exactly = 0) { policiesDeployer.arePoliciesDeployed() }
            }
        }
    }

    given("policies that have not been deployed yet") {
        every { policiesDeployer.policiesStatus() } returns PoliciesStatus.NotChecked

        `when`("the health check is called") {
            val healthCheckResponse = opaReadinessHealthCheck.call()

            then("ZAC is not ready") {
                healthCheckResponse.status shouldBe HealthCheckResponse.Status.DOWN
                healthCheckResponse.data.get()["error"] shouldBe "The policies have not been deployed to OPA yet"
            }
        }
    }

    given("OPA that lost the policies, because its container restarted") {
        every { policiesDeployer.policiesStatus() } returns PoliciesStatus.Missing

        `when`("the health check is called") {
            val healthCheckResponse = opaReadinessHealthCheck.call()

            then("ZAC is not ready and names the missing module") {
                healthCheckResponse.status shouldBe HealthCheckResponse.Status.DOWN
                healthCheckResponse.data.get()["error"] shouldBe "OPA has no policy module 'screen-event-ontvangers'"
            }
        }
    }

    given("OPA that could not be reached by the last check") {
        every { policiesDeployer.policiesStatus() } returns PoliciesStatus.Unreachable("fakeConnectionRefused")

        `when`("the health check is called") {
            val healthCheckResponse = opaReadinessHealthCheck.call()

            then("ZAC is not ready and gives the error") {
                healthCheckResponse.status shouldBe HealthCheckResponse.Status.DOWN
                healthCheckResponse.data.get()["error"] shouldBe "fakeConnectionRefused"
            }
        }
    }
})
