/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import jakarta.json.JsonObject
import nl.info.client.notificaties.model.generated.Notificatie
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Notification
import nl.info.zac.notification.Resource
import nl.info.zac.notification.inbox.deliveryIdentity

/**
 * Reads a classic notification into the [Notificatie] of the consumer OAS, and from there into a [ChangeEvent].
 */
object ClassicNotificationReader {
    private const val TEST_CHANNEL_CODE = "test"
    private const val KANAAL_MAX_LENGTH = 50
    private const val CODE_MAX_LENGTH = 100
    private const val KENMERK_MAX_LENGTH = 1000
    private const val URL_MAX_LENGTH = 1000

    fun read(json: JsonObject): NotificationReadResult {
        val fields = JsonFieldReader(json)
        val notificatie = Notificatie()
            .kanaal(fields.requiredString("kanaal", maxLength = KANAAL_MAX_LENGTH))
            .hoofdObject(fields.requiredUri("hoofdObject", maxLength = URL_MAX_LENGTH))
            .resource(fields.requiredString("resource", maxLength = CODE_MAX_LENGTH))
            .resourceUrl(fields.requiredUri("resourceUrl", maxLength = URL_MAX_LENGTH))
            .actie(fields.requiredString("actie", maxLength = CODE_MAX_LENGTH))
            .aanmaakdatum(fields.requiredDateTime("aanmaakdatum")?.toOffsetDateTime())
            .kenmerken(fields.stringMap("kenmerken", maxValueLength = KENMERK_MAX_LENGTH))
        return when {
            fields.invalidParams.isNotEmpty() -> NotificationReadResult.Invalid(fields.invalidParams)
            notificatie.kanaal == TEST_CHANNEL_CODE -> NotificationReadResult.TestNotification
            else -> notificatie.toNotification()
                ?.let { NotificationReadResult.Valid(it.deliveryIdentity(), it.toChangeEvent()) }
                ?: NotificationReadResult.UnknownCode
        }
    }

    /**
     * The adapters of the codes log each code that ZAC does not know.
     */
    private fun Notificatie.toNotification(): Notification? {
        val channel = Channel.Adapter().adaptFromJson(kanaal)
        val resource = Resource.Adapter().adaptFromJson(resource)
        val action = Action.Adapter().adaptFromJson(actie)
        if (channel == null || resource == null || action == null) {
            return null
        }
        return Notification(
            channel = channel,
            mainResourceUrl = hoofdObject,
            resource = resource,
            resourceUrl = resourceUrl,
            action = action,
            creationDateTime = aanmaakdatum.toZonedDateTime(),
            properties = kenmerken.orEmpty().toMutableMap()
        )
    }
}
