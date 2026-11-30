/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.cache.log

import nl.info.zac.log.LogEvent
import nl.info.zac.log.Outcome

class ZtcCachesRefreshCompleted(
    val outcome: Outcome,
    val durationMs: Long
) : LogEvent("Refresh of the ZTC caches completed")
