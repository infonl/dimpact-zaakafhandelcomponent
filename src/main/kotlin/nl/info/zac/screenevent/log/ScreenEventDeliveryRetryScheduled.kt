/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.event.Opcode
import nl.info.zac.log.LogEvent
import nl.info.zac.screenevent.event.ScreenEventType

class ScreenEventDeliveryRetryScheduled(
    val opcode: Opcode,
    val screenEventType: ScreenEventType,
    val attempt: Int,
    val delayMs: Long,
    val errorType: String
) : LogEvent("Audience of screen event unavailable, so its delivery is tried again later")
