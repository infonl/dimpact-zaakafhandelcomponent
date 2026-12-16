/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent

/**
 * The lease of a notification expired while this ZAC instance handled it, and another instance claimed it. This
 * instance stops handling it and leaves it to the other one.
 */
class NotificationLeaseLost(
    val receivedNotificationId: Long
) : LogEvent("Lease of a received notification was lost to another instance")
