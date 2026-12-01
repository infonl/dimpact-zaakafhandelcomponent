/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.log.LogEvent

class ScreenEventsResyncedAfterRejection(
    val closedConnections: Int
) : LogEvent("Delivery executor was full, so every connection is closed to make its client resync")
