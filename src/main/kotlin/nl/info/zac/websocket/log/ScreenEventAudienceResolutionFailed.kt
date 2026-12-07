/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.log

import nl.info.zac.event.Opcode
import nl.info.zac.log.LogEvent
import nl.info.zac.websocket.event.ScreenEventType

class ScreenEventAudienceResolutionFailed(
    val opcode: Opcode,
    val screenEventType: ScreenEventType,
    val errorType: String
) : LogEvent("No audience for screen event, so it is sent to nobody")
