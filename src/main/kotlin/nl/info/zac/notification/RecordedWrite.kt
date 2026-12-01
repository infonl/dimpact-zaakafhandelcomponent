/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import nl.info.zac.screenevent.event.ScreenEvent
import java.time.Instant

/**
 * A write that a user made through ZAC to a ZGW API, with the browser tab that made it, if any. ZAC recorded it [at]
 * by its own clock; [writtenAt] is when the ZGW API answered by the clock of that API, which also sets the
 * `aanmaakdatum` of the notification about the write.
 */
class RecordedWrite internal constructor(
    internal val resourceKey: Pair<String, Action>,
    val actorUsername: String,
    val originTabId: String?,
    internal val at: Instant,
    private val directScreenEvents: DirectScreenEvents?,
    internal val writtenAt: Instant = at
) {
    /**
     * Whether ZAC already sent [screenEvent] itself for this write, so that its notification must not send it again.
     */
    fun isSentDirectly(screenEvent: ScreenEvent) = directScreenEvents?.contains(screenEvent) == true
}
