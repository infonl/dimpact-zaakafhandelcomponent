/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.log

import nl.info.zac.log.LogEvent
import nl.info.zac.websocket.ZaakFactSource
import nl.info.zac.websocket.event.ScreenEventType

class ScreenEventDeliverySummarized(
    val eventsPerType: Map<ScreenEventType, Long>,
    val messagesPerType: Map<ScreenEventType, Long>,
    val zaakFactsPerSource: Map<ZaakFactSource, Long>,
    val durationMs: Long
) : LogEvent("Routed screen event delivery since start")
