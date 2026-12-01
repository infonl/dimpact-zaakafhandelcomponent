/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.delivery

import java.time.Instant

/**
 * Makes the clients that may have missed a screen event read everything again.
 */
interface ScreenEventResync {
    /**
     * Makes every client that was connected before [instant] read everything again.
     *
     * @return the number of connections that were told to
     */
    fun resyncConnectedBefore(instant: Instant): Int
}
