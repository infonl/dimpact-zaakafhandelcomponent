/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.event

import jakarta.enterprise.context.RequestScoped
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * The browser tab that sent the current REST request, from the [CLIENT_ID_HEADER] header.
 */
@RequestScoped
@AllOpen
@NoArgConstructor
class RequestOrigin {
    companion object {
        const val CLIENT_ID_HEADER = "X-ZAC-Client-Id"
    }

    var tabId: String? = null
}
