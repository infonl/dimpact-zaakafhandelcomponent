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
import jakarta.ws.rs.ProcessingException
import nl.info.zac.util.PoliciesDeployer
import org.eclipse.microprofile.health.HealthCheckResponse

class OpaReadinessHealthCheckTest : BehaviorSpec({
    val policiesDeployer = mockk<PoliciesDeployer>()
    val opaReadinessHealthCheck = OpaReadinessHealthCheck(policiesDeployer)

    afterEach {
        checkUnnecessaryStub()
    }

    given("OPA that has the policies of ZAC") {
        every { policiesDeployer.arePoliciesDeployed() } returns true

        `when`("the health check is called") {
            val healthCheckResponse = opaReadinessHealthCheck.call()

            then("ZAC is ready") {
                healthCheckResponse.status shouldBe HealthCheckResponse.Status.UP
                healthCheckResponse.name shouldBe "nl.info.zac.health.OpaReadinessHealthCheck"
            }
        }
    }

    given("OPA that lost the policies, because its container restarted") {
        every { policiesDeployer.arePoliciesDeployed() } returns false

        `when`("the health check is called") {
            val healthCheckResponse = opaReadinessHealthCheck.call()

            then("ZAC is not ready and names the missing module") {
                healthCheckResponse.status shouldBe HealthCheckResponse.Status.DOWN
                healthCheckResponse.data.get()["error"] shouldBe "OPA has no policy module 'screen-event-ontvangers'"
            }
        }
    }

    given("OPA that cannot be reached") {
        every { policiesDeployer.arePoliciesDeployed() } throws ProcessingException("fakeConnectionRefused")

        `when`("the health check is called") {
            val healthCheckResponse = opaReadinessHealthCheck.call()

            then("ZAC is not ready and gives the error") {
                healthCheckResponse.status shouldBe HealthCheckResponse.Status.DOWN
                healthCheckResponse.data.get()["error"] shouldBe "fakeConnectionRefused"
            }
        }
    }
})
