/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import nl.info.zac.authentication.LoggedInUser

/**
 * A client that receives screen events: one browser tab, independent of the transport.
 */
interface ScreenEventConnection {
    val tabId: String

    /**
     * The user as REST calls see it at this moment, or `null` once the session has ended.
     */
    fun loggedInUser(): LoggedInUser?

    fun send(json: String)
}
