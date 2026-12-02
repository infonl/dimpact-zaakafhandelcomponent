/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.event.Opcode
import nl.info.zac.log.LogEvent
import nl.info.zac.screenevent.event.ScreenEventType

class ScreenEventDeliveryGaveUp(
    val opcode: Opcode,
    val screenEventType: ScreenEventType,
    val attempts: Int,
    val closedConnections: Int
) : LogEvent("Audience of screen event stayed unavailable, so every connection is closed to make its client resync")
