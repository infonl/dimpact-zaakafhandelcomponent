/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.log.LogEvent
import nl.info.zac.screenevent.ZaakFactSource
import nl.info.zac.screenevent.event.ScreenEventType

@Suppress("LongParameterList")
class ScreenEventDeliverySummarized(
    val eventsPerType: Map<ScreenEventType, Long>,
    val messagesPerType: Map<ScreenEventType, Long>,
    val zaakFactsPerSource: Map<ZaakFactSource, Long>,
    val durationMs: Long,
    val pendingDeliveries: Long,
    val maxPendingDeliveries: Long,
    val rejectedEvents: Long,
    val coalescedEvents: Long,
    val retriedDeliveries: Long,
    val resyncs: Long
) : LogEvent("Routed screen event delivery since start")
