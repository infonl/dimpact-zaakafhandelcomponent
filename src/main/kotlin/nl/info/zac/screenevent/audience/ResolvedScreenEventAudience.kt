/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

/**
 * The [audience] of a screen event, and what [routed] does once the event reached it.
 */
class ResolvedScreenEventAudience(
    val audience: ScreenEventAudience,
    val routed: () -> Unit = {}
)
