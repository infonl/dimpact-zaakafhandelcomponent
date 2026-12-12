/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin.notification.model

import nl.info.zac.notification.inbox.HandlerStatus
import nl.info.zac.notification.inbox.ReceivedNotification
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.net.URI
import java.time.ZonedDateTime

/**
 * A received notification that failed for good, with the handlers that failed.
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
    var mislukteHandlers: List<RestMisluktNotificatieHandler>
)

@NoArgConstructor
@AllOpen
data class RestMisluktNotificatieHandler(
    var naam: String,
    var pogingen: Int,
    var laatsteFout: String?
)

fun ReceivedNotification.toRestMisluktNotificatie() = RestMisluktNotificatie(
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
        RestMisluktNotificatieHandler(naam = it.name.code, pogingen = it.attempts, laatsteFout = it.lastError)
    }
)
