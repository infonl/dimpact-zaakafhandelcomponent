/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.json.bind.adapter.JsonbAdapter
import org.apache.commons.lang3.NotImplementedException
import java.time.ZonedDateTime

class NotificationDateTimeAdapter : JsonbAdapter<ZonedDateTime, String> {
    override fun adaptToJson(dateTime: ZonedDateTime): String = throw NotImplementedException()

    override fun adaptFromJson(dateTime: String) = dateTime.toNotificationDateTime()
}
