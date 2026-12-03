/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.util.filter

import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerRequestFilter
import jakarta.ws.rs.core.UriInfo
import jakarta.ws.rs.ext.Provider
import nl.info.zac.log.ZacLogger

/**
 * Describes the REST request of the current unit of work with its path template, such as `/rest/zaken/zaak/{uuid}`,
 * instead of its path: a path parameter can be personal data, such as a BSN.
 */
@Provider
class UnitOfWorkPathFilter : ContainerRequestFilter {
    override fun filter(containerRequestContext: ContainerRequestContext) {
        ZacLogger.currentUnitOfWork()?.path = "/rest/" + containerRequestContext.uriInfo.toPathTemplate()
    }
}

/**
 * The path of the request with the value of every path parameter replaced by its name, such as `zaken/zaak/{uuid}`.
 */
fun UriInfo.toPathTemplate(): String {
    val pathParameterNamesByValue = pathParameters.entries
        .flatMap { (name, values) -> values.map { it to name } }
        .toMap()
    return path.trimStart('/').split('/').joinToString("/") { segment ->
        pathParameterNamesByValue[segment]?.let { "{$it}" } ?: segment
    }
}
