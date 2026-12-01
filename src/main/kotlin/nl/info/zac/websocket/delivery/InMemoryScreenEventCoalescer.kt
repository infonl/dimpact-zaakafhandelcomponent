/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.delivery

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.event.Opcode
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.audience.ScreenEventAudience
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/**
 * Delivers the first of identical events at once and, when more follow within [COALESCING_WINDOW], the last of
 * those once at the end of the window. A client that read the data on the first event thereby still reads a change
 * that the later events report. Events are identical when they have the same type, opcode, resource, detail, actor,
 * origin tab and audience set by their producer.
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
