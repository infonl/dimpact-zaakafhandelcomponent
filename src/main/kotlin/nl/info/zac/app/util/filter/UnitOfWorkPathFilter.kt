/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.util.filter

import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerRequestFilter
import jakarta.ws.rs.ext.Provider
import nl.info.zac.log.ZacLogger

/**
 * Describes the REST request of the current unit of work with the path template of the matched resource method, such
 * as `/rest/zaken/zaak/{uuid}`, instead of its path: a path or matrix parameter can be personal data, such as a BSN.
 */
@Provider
class UnitOfWorkPathFilter : ContainerRequestFilter {
    override fun filter(containerRequestContext: ContainerRequestContext) {
        ZacLogger.currentUnitOfWork()?.path = containerRequestContext.uriInfo.matchedResourceTemplate
    }
}
