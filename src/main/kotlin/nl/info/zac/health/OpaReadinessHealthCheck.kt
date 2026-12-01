/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.health

import io.opentelemetry.instrumentation.annotations.WithSpan
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.time.ZacTime
import nl.info.zac.util.AllOpen
import nl.info.zac.util.PoliciesDeployer
import nl.info.zac.util.PoliciesDeployer.PoliciesStatus
import org.eclipse.microprofile.health.HealthCheck
import org.eclipse.microprofile.health.HealthCheckResponse
import org.eclipse.microprofile.health.Readiness

/**
 * ZAC is not ready while OPA lacks its policies, for example right after the OPA container restarted, because
 * every authorization and every screen event needs them. [PoliciesDeployer] deploys them again.
 * It reports the last check of [PoliciesDeployer] instead of calling OPA, because a probe must answer within its
 * timeout of 1 s, while a call to an OPA that hangs waits for the read timeout.
 */
@Readiness
@ApplicationScoped
@AllOpen
class OpaReadinessHealthCheck @Inject constructor(
    private val policiesDeployer: PoliciesDeployer
) : HealthCheck {
    @WithSpan(value = "GET OpaReadinessHealthCheck")
    override fun call(): HealthCheckResponse =
        when (val policiesStatus = policiesDeployer.policiesStatus()) {
            PoliciesStatus.Deployed -> HealthCheckResponse.up(OpaReadinessHealthCheck::class.java.name)
            PoliciesStatus.NotChecked -> down("The policies have not been deployed to OPA yet")
            PoliciesStatus.Missing -> down("OPA has no policy module '${PoliciesDeployer.LAST_MODULE_ID}'")
            is PoliciesStatus.Unreachable -> down(policiesStatus.error)
        }

    private fun down(error: String?) =
        HealthCheckResponse
            .named(OpaReadinessHealthCheck::class.java.name)
            .withData("time", ZacTime.now().toOffsetDateTime().toString())
            .withData("error", error)
            .down()
            .build()
}
