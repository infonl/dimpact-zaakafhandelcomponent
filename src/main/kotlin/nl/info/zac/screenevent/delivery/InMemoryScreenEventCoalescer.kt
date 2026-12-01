/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.delivery

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.event.Opcode
import nl.info.zac.screenevent.ScreenEventDeliveryStatistics
import nl.info.zac.screenevent.audience.ScreenEventAudience
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/**
 * Delivers the last of the identical events that follow within [COALESCING_WINDOW] too, not only the first, because
 * a client that read the data on the first event must still read a change that the later events report.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
class InMemoryScreenEventCoalescer @Inject constructor(
    private val screenEventDeliveryScheduler: ScreenEventDeliveryScheduler,
    private val screenEventDeliveryStatistics: ScreenEventDeliveryStatistics
) : ScreenEventCoalescer {
    companion object {
        val COALESCING_WINDOW: Duration = Duration.ofMillis(250)
    }

    private data class CoalescingKey(
        val objectType: ScreenEventType,
        val opcode: Opcode,
        val resource: String,
        val detail: String?,
        val actorUsername: String?,
        val originTabId: String?,
        val audience: ScreenEventAudience?
    )

    private class CoalescingWindow(var lastFollowingEvent: ScreenEvent? = null)

    private val openWindows = ConcurrentHashMap<CoalescingKey, CoalescingWindow>()

    override fun coalesce(event: ScreenEvent, deliver: (ScreenEvent) -> Unit) {
        val key = CoalescingKey(
            objectType = event.objectType,
            opcode = event.opcode,
            resource = event.objectId.resource,
            detail = event.objectId.detail,
            actorUsername = event.actorUsername,
            originTabId = event.originTabId,
            audience = event.audience
        )
        var isWindowOpened = false
        openWindows.compute(key) { _, window ->
            if (window == null) {
                isWindowOpened = true
                CoalescingWindow()
            } else {
                if (window.lastFollowingEvent != null) screenEventDeliveryStatistics.recordCoalesced()
                window.apply { lastFollowingEvent = event }
            }
        }
        if (isWindowOpened) {
            screenEventDeliveryScheduler.runLater(
                event = event,
                delay = COALESCING_WINDOW,
                step = { closeWindow(key, deliver) },
                rejected = { openWindows.remove(key) }
            )
            deliver(event)
        }
    }

    private fun closeWindow(key: CoalescingKey, deliver: (ScreenEvent) -> Unit) {
        openWindows.remove(key)?.lastFollowingEvent?.let { coalesce(it, deliver) }
    }
}
