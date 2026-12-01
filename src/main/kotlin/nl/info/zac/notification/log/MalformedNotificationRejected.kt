/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent

object MalformedNotificationRejected : LogEvent("Rejected a notification that is not valid JSON or misses a required field")
