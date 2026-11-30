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
import org.eclipse.microprofile.health.HealthCheck
import org.eclipse.microprofile.health.HealthCheckResponse
import org.eclipse.microprofile.health.Readiness

/**
 * ZAC is not ready while OPA lacks its policies, for example right after the OPA container restarted, because
 * every authorization and every screen event needs them. [PoliciesDeployer] deploys them again.
 */
@Readiness
@ApplicationScoped
@AllOpen
class OpaReadinessHealthCheck @Inject constructor(
    private val policiesDeployer: PoliciesDeployer
) : HealthCheck {
    @WithSpan(value = "GET OpaReadinessHealthCheck")
    override fun call(): HealthCheckResponse =
        try {
            if (policiesDeployer.arePoliciesDeployed()) {
                HealthCheckResponse.up(OpaReadinessHealthCheck::class.java.name)
            } else {
                down("OPA has no policy module '${PoliciesDeployer.LAST_MODULE_ID}'")
            }
        } catch (@Suppress("TooGenericExceptionCaught") exception: Throwable) {
            down(exception.message)
        }

    private fun down(error: String?) =
        HealthCheckResponse
            .named(OpaReadinessHealthCheck::class.java.name)
            .withData("time", ZacTime.now().toOffsetDateTime().toString())
            .withData("error", error)
            .down()
            .build()
}
