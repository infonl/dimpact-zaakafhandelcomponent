/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import jakarta.annotation.Priority
import jakarta.inject.Inject
import jakarta.ws.rs.Priorities
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerRequestFilter
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.ext.Provider
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.security.MessageDigest

/**
 * Checks the secret of Open Notificaties before any reader interceptor or the resource reads the body, because the
 * notification endpoint is outside the OIDC protection of ZAC.
 */
@Provider
@NotificatiesConsumerApi
@Priority(Priorities.AUTHENTICATION)
@NoArgConstructor
class NotificationSecretFilter @Inject constructor(
    @ConfigProperty(name = "OPEN_NOTIFICATIONS_API_SECRET_KEY")
    private val secret: String
) : ContainerRequestFilter {
    override fun filter(requestContext: ContainerRequestContext) {
        if (!isSecret(requestContext.getHeaderString(HttpHeaders.AUTHORIZATION))) {
            requestContext.abortWith(NotificationProblems.forbidden())
        }
    }

    private fun isSecret(authorization: String?) =
        authorization != null && MessageDigest.isEqual(secret.toByteArray(), authorization.toByteArray())
}
