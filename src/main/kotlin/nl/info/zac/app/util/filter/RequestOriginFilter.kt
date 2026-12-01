/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.util.filter

import jakarta.inject.Inject
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerRequestFilter
import jakarta.ws.rs.ext.Provider
import nl.info.zac.event.RequestOrigin
import nl.info.zac.event.RequestOrigin.Companion.CLIENT_ID_HEADER
import nl.info.zac.screenevent.parseTabId
import nl.info.zac.util.NoArgConstructor

@Provider
@NoArgConstructor
class RequestOriginFilter @Inject constructor(
    private val requestOrigin: RequestOrigin
) : ContainerRequestFilter {
    override fun filter(context: ContainerRequestContext) {
        requestOrigin.tabId = parseTabId(context.getHeaderString(CLIENT_ID_HEADER))
    }
}
