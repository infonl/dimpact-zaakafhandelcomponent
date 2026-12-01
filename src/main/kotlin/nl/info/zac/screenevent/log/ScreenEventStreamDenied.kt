/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.log.LogEvent

class ScreenEventStreamDenied(
    val tabId: String
) : LogEvent("Screen event stream denied, no logged-in user")
