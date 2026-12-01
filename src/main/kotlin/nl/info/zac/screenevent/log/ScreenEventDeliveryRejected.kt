/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.event.Opcode
import nl.info.zac.log.LogEvent
import nl.info.zac.screenevent.event.ScreenEventType

class ScreenEventDeliveryRejected(
    val opcode: Opcode,
    val screenEventType: ScreenEventType,
    val pendingDeliveries: Long
) : LogEvent("Screen event delivery executor is full, so the screen event is not sent")
