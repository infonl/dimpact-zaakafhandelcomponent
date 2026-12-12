/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent

/**
 * ZAC could not store a received notification, for example because the database was not available. It answered
 * `500`, so that Open Notificaties delivers the notification again.
 */
data object NotificationNotStored : LogEvent("Storing a received notification failed")
