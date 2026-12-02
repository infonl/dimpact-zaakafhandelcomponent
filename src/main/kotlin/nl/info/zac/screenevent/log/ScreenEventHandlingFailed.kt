/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.log.LogEvent

data object ScreenEventHandlingFailed : LogEvent("Asynchronous guard: handling a screen event failed")
