/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.event

import nl.info.zac.screenevent.event.ScreenEvent

/**
 * A screen event that may only be sent once the transaction that changed its data has committed.
 */
class CommittedScreenEvent(val screenEvent: ScreenEvent)
