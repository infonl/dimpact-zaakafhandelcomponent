/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import jakarta.ws.rs.ProcessingException
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.Response
import nl.info.client.zgw.shared.exception.ZgwErrorException
import nl.info.client.zgw.shared.exception.ZgwRuntimeException
import nl.info.zac.policy.exception.OpaRuleNotConfiguredException

/**
 * The audience of a screen event cannot be determined now, because Open Zaak or OPA failed in a way that can pass,
 * so the delivery can be tried again later.
 */
class ScreenEventAudienceUnavailableException(cause: RuntimeException) : RuntimeException(cause)

internal fun RuntimeException.isTransientFailure() =
    when (this) {
        is ProcessingException -> true
        is WebApplicationException -> isTransientStatus(response.status)
        is ZgwErrorException -> isTransientStatus(zgwError.status)
        is ZgwRuntimeException -> true
        is OpaRuleNotConfiguredException -> true
        else -> false
    }

private fun isTransientStatus(status: Int) =
    status == Response.Status.TOO_MANY_REQUESTS.statusCode ||
        status >= Response.Status.INTERNAL_SERVER_ERROR.statusCode
