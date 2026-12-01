/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.delivery

import nl.info.zac.screenevent.event.ScreenEvent

/**
 * Collapses identical screen events that follow each other closely into fewer deliveries.
 */
interface ScreenEventCoalescer {
    /**
     * Calls [deliver] with [event] now, or later, once for all the identical events that follow it closely.
     */
    fun coalesce(event: ScreenEvent, deliver: (ScreenEvent) -> Unit)
}
