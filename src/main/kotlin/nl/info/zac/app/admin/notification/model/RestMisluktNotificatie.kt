/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin.notification.model

import jakarta.json.bind.annotation.JsonbProperty
import nl.info.zac.notification.inbox.FailedNotification
import nl.info.zac.notification.inbox.HandlerStatus
import nl.info.zac.notification.inbox.ReceivedNotification
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.net.URI
import java.time.ZonedDateTime

/**
 * A received notification that failed for good, with the handlers that failed. A notification that this version of ZAC
 * cannot read is not [isLeesbaar]; its codes are then shown as stored, and [mislukteHandlers] holds every stored handler
 * with its stored status, because the worker sets only the notification to failed when it cannot read it.
 */
@NoArgConstructor
@AllOpen
@Suppress("LongParameterList")
data class RestMisluktNotificatie(
    var id: Long,
    var vorm: String,
    var kanaal: String,
    var resource: String,
    var actie: String,
    var hoofdObject: URI,
    var resourceUrl: URI,
    var aanmaakdatum: ZonedDateTime,
    var ontvangenOp: ZonedDateTime,
    var laatstePoging: ZonedDateTime?,
    var pogingen: Int,
    var mislukteHandlers: List<RestMisluktNotificatieHandler>,

    @get:JsonbProperty("isLeesbaar")
    @set:JsonbProperty("isLeesbaar")
    var isLeesbaar: Boolean
)

fun FailedNotification.toRestMisluktNotificatie() = when (this) {
    is FailedNotification.Readable -> notification.toRestMisluktNotificatie()
    is FailedNotification.Unreadable -> toRestMisluktNotificatie()
}

private fun ReceivedNotification.toRestMisluktNotificatie() = RestMisluktNotificatie(
    id = id,
    vorm = form.name,
    kanaal = changeEvent.channel.name,
    resource = changeEvent.resource.name,
    actie = changeEvent.action.name,
    hoofdObject = changeEvent.mainResourceUrl,
    resourceUrl = changeEvent.resourceUrl,
    aanmaakdatum = changeEvent.creationDateTime,
    ontvangenOp = receivedAt,
    laatstePoging = lastAttemptAt,
    pogingen = attempts,
    mislukteHandlers = handlers.filter { it.status == HandlerStatus.MISLUKT }.map {
        RestMisluktNotificatieHandler(
            naam = it.name.code,
            status = it.status.name,
            pogingen = it.attempts,
            laatsteFout = it.lastError
        )
    },
    isLeesbaar = true
)

private fun FailedNotification.Unreadable.toRestMisluktNotificatie() = RestMisluktNotificatie(
    id = id,
    vorm = form,
    kanaal = channel,
    resource = resource,
    actie = action,
    hoofdObject = URI(mainResourceUrl),
    resourceUrl = URI(resourceUrl),
    aanmaakdatum = creationDateTime,
    ontvangenOp = receivedAt,
    laatstePoging = lastAttemptAt,
    pogingen = attempts,
    mislukteHandlers = handlers.map {
        RestMisluktNotificatieHandler(naam = it.code, status = it.status, pogingen = it.attempts, laatsteFout = it.lastError)
    },
    isLeesbaar = false
)
