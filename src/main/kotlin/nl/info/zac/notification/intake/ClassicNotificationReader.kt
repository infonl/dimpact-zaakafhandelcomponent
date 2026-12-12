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
import nl.info.zac.notification.inbox.DeliveryIdentity
import nl.info.zac.notification.inbox.deliveryIdentity

sealed interface NotificationReadResult {
    data class Valid(val identity: DeliveryIdentity, val changeEvent: ChangeEvent) : NotificationReadResult

    data class Invalid(val invalidParams: List<InvalidParam>) : NotificationReadResult

    /**
     * A valid notification with a kanaal, resource or actie that ZAC does not know; the code is logged.
     */
    data object UnknownCode : NotificationReadResult

    /**
     * The notification of kanaal `test` that Open Notificaties sends to check the callback URL of an abonnement.
     */
    data object TestNotification : NotificationReadResult
}

/**
 * Reads a classic notification into the [Notificatie] of the consumer OAS, and from there into a [ChangeEvent].
 */
object ClassicNotificationReader {
    private const val TEST_CHANNEL_CODE = "test"

    fun read(json: JsonObject): NotificationReadResult {
        val fields = JsonFieldReader(json)
        val notificatie = Notificatie()
            .kanaal(fields.requiredString("kanaal"))
            .hoofdObject(fields.requiredUri("hoofdObject"))
            .resource(fields.requiredString("resource"))
            .resourceUrl(fields.requiredUri("resourceUrl"))
            .actie(fields.requiredString("actie"))
            .aanmaakdatum(fields.requiredDateTime("aanmaakdatum")?.toOffsetDateTime())
            .kenmerken(fields.stringMap("kenmerken"))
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
