/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import nl.info.zac.screenevent.event.ScreenEvent
import java.util.concurrent.atomic.AtomicInteger

/**
 * The screen events that ZAC sends itself for the writes made in one call of
 * [NotificationEchoCorrelation.sendScreenEventsDirectly], including those of the calls around it.
 */
internal class DirectScreenEvents(
    private val screenEvents: Set<ScreenEvent>,
    private val enclosing: DirectScreenEvents?
) {
    private val writeCount = AtomicInteger()

    val hasWrites get() = writeCount.get() > 0

    fun contains(screenEvent: ScreenEvent): Boolean =
        screenEvent in screenEvents || enclosing?.contains(screenEvent) == true

    fun countWrite() {
        writeCount.incrementAndGet()
        enclosing?.countWrite()
    }
}
