/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import nl.info.zac.websocket.event.ScreenEvent
import java.time.Instant

/**
 * A write that a user made through ZAC to a ZGW API, with the browser tab that made it, if any.
 */
class RecordedWrite internal constructor(
    internal val resourceKey: Pair<String, Action>,
    val actorUsername: String,
    val originTabId: String?,
    internal val at: Instant,
    private val directScreenEvents: DirectScreenEvents?
) {
    /**
     * Whether ZAC already sent [screenEvent] itself for this write, so that its notification must not send it again.
     */
    fun isSentDirectly(screenEvent: ScreenEvent) = directScreenEvents?.contains(screenEvent) == true
}
