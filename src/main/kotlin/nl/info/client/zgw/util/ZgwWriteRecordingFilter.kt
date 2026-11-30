/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.util

import jakarta.enterprise.inject.spi.CDI
import jakarta.ws.rs.client.ClientRequestContext
import jakarta.ws.rs.client.ClientResponseContext
import jakarta.ws.rs.client.ClientResponseFilter
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.Response
import nl.info.client.zgw.util.log.ZgwWriteRecordingFailed
import nl.info.zac.authentication.LoggedInUserProvider.Companion.FUNCTIONEEL_GEBRUIKER
import nl.info.zac.authentication.LoggedInUserProvider.Companion.PRODUCTAANVRAAG_GEBRUIKER
import nl.info.zac.authentication.loggedInUserInScopeOrNull
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.Action
import nl.info.zac.notification.NotificationEchoCorrelation
import java.net.URI

/**
 * Records each successful write to a ZGW API with the user who made it, for [NotificationEchoCorrelation]. A created
 * resource is named by the `Location` header of the response, any other by the URL of the request.
 */
class ZgwWriteRecordingFilter : ClientResponseFilter {
    companion object {
        private val LOG = ZacLogger.getLogger(ZgwWriteRecordingFilter::class)
        private val SYSTEM_USERNAMES = setOf(FUNCTIONEEL_GEBRUIKER.username, PRODUCTAANVRAAG_GEBRUIKER.username)
    }

    override fun filter(requestContext: ClientRequestContext, responseContext: ClientResponseContext) {
        val action = actionOf(requestContext.method)
            ?.takeIf { responseContext.statusInfo.family == Response.Status.Family.SUCCESSFUL }
        val resourceUrl = when (action) {
            null -> null
            Action.CREATE -> responseContext.getHeaderString(HttpHeaders.LOCATION)?.let(URI::create)
            else -> requestContext.uri
        }
        if (action != null && resourceUrl != null) {
            recordWrite(resourceUrl, action)
        }
    }

    /**
     * Records only the write of a user in scope, so that background work neither creates a session nor logs a
     * fallback to the functionele gebruiker here. A write that cannot be recorded still succeeded; its notification
     * then has the functionele gebruiker as actor.
     */
    private fun recordWrite(resourceUrl: URI, action: Action) {
        val actorUsername = loggedInUserInScopeOrNull()?.username?.takeIf { it !in SYSTEM_USERNAMES } ?: return
        try {
            // the rest client creates its providers itself, so CDI does not inject into this filter
            CDI.current().select(NotificationEchoCorrelation::class.java).get()
                .recordWrite(resourceUrl, action, actorUsername)
        } catch (exception: IllegalStateException) {
            LOG.warning(ZgwWriteRecordingFailed(action = action, resourceUrl = resourceUrl), exception)
        }
    }

    private fun actionOf(method: String) =
        when (method) {
            "POST" -> Action.CREATE
            "PUT", "PATCH" -> Action.UPDATE
            "DELETE" -> Action.DELETE
            else -> null
        }
}
