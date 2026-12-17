/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import java.util.UUID

/**
 * A notification that this ZAC instance claimed, with the [token] of its lease.
 */
data class NotificationClaim(val id: Long, val token: UUID)
