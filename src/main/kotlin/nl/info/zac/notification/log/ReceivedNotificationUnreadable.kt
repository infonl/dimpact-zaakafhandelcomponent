/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent

/**
 * The worker could not read a stored notification, for example because it holds a code that this version of ZAC no
 * longer knows. It is marked as failed for good, so that it is not claimed again.
 */
class ReceivedNotificationUnreadable(
    val receivedNotificationId: Long
) : LogEvent("Received notification cannot be read and failed for good")
