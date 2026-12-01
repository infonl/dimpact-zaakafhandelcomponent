/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.log.Employee
import nl.info.zac.log.LogEvent

class ScreenEventStreamOpened(
    val employee: Employee,
    val tabId: String
) : LogEvent("Screen event stream opened")
