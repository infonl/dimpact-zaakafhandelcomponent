/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.json.Json
import jakarta.json.JsonException
import jakarta.json.JsonObject
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.core.Context
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.notification.inbox.DeliveryIdentity
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotificationRepository
import nl.info.zac.notification.inbox.StoreOutcome
import nl.info.zac.notification.inbox.deliveryIdentity
import nl.info.zac.notification.intake.ClassicNotificationReader
import nl.info.zac.notification.intake.InvalidParam
import nl.info.zac.notification.intake.InvalidParamCode
import nl.info.zac.notification.intake.NON_FIELD_ERRORS
import nl.info.zac.notification.intake.NotificatiesConsumerApi
import nl.info.zac.notification.intake.NotificationProblems
import nl.info.zac.notification.intake.NotificationReadResult
import nl.info.zac.notification.log.MalformedNotificationRejected
import nl.info.zac.notification.log.NotificationNotStored
import nl.info.zac.notification.log.NotificationReceived
import nl.info.zac.notification.log.TestNotificationReceived
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.io.StringReader

/**
 * The webhook of the consumer OAS of the Notificaties API: it stores each notification that ZAC needs to know about
 * and answers at once; [NotificationProcessor] handles it.
 *
 * The resource has no `@Consumes` and reads the body itself, so that every error, also a wrong content type or a body
 * that is not JSON, gets the problem details of the OAS instead of a response of RESTEasy.
 */
@Path("notificaties")
@Singleton
@NotificatiesConsumerApi
@NoArgConstructor
@AllOpen
class NotificationReceiver @Inject constructor(
    private val changeEventHandlers: ChangeEventHandlers,
    private val receivedNotificationRepository: ReceivedNotificationRepository,
    private val notificationProcessor: NotificationProcessor,

    @ConfigProperty(name = "OPEN_NOTIFICATIONS_API_SECRET_KEY")
    private val secret: String
) {
    companion object {
        private val LOG = ZacLogger.getLogger(NotificationReceiver::class)
    }

    @POST
    @Suppress("TooGenericExceptionCaught")
    fun notificatieReceive(@Context headers: HttpHeaders, body: String?): Response =
        try {
            when {
                !isAuthenticated(headers) -> NotificationProblems.forbidden()
                !isJson(headers) -> NotificationProblems.unsupportedMediaType()
                else -> readJsonObject(body)?.let { respondTo(ClassicNotificationReader.read(it)) }
                    ?: rejectBodyThatIsNotJson()
            }
        } catch (exception: Exception) {
            LOG.severe(NotificationNotStored, exception)
            NotificationProblems.serverError()
        }

    /**
     * Stores a notification that was read already, as [notificatieReceive] does for the body of a request.
     */
    fun notificatieReceive(headers: HttpHeaders, notification: Notification): Response =
        if (isAuthenticated(headers)) {
            accept(notification.deliveryIdentity(), notification.toChangeEvent())
        } else {
            NotificationProblems.forbidden()
        }

    private fun respondTo(readResult: NotificationReadResult): Response = when (readResult) {
        is NotificationReadResult.Valid -> accept(readResult.identity, readResult.changeEvent)
        is NotificationReadResult.Invalid -> reject(readResult.invalidParams)
        NotificationReadResult.UnknownCode -> Response.noContent().build()
        NotificationReadResult.TestNotification -> Response.noContent().build().also {
            LOG.info(TestNotificationReceived)
        }
    }

    /**
     * A notification that ZAC received before is not stored again, so that it is handled once.
     */
    private fun accept(identity: DeliveryIdentity, changeEvent: ChangeEvent): Response {
        val storeOutcome = receivedNotificationRepository.store(
            identity = identity,
            changeEvent = changeEvent,
            handlers = changeEventHandlers.applyingTo(changeEvent).map { it.name }
        )
        LOG.info(changeEvent.toNotificationReceived(storeOutcome))
        if (storeOutcome == StoreOutcome.STORED || storeOutcome == StoreOutcome.SCHEDULED_AGAIN) {
            notificationProcessor.wakeUp()
        }
        return Response.noContent().build()
    }

    private fun rejectBodyThatIsNotJson() = reject(
        listOf(InvalidParam(NON_FIELD_ERRORS, InvalidParamCode.PARSE_ERROR, "The body is not a JSON object."))
    )

    private fun reject(invalidParams: List<InvalidParam>): Response {
        LOG.warning(MalformedNotificationRejected)
        return NotificationProblems.invalid(invalidParams)
    }

    private fun readJsonObject(body: String?): JsonObject? =
        try {
            body?.let { Json.createReader(StringReader(it)).use { reader -> reader.readObject() } }
        } catch (_: JsonException) {
            null
        }

    private fun isAuthenticated(headers: HttpHeaders) = secret == headers.getHeaderString(HttpHeaders.AUTHORIZATION)

    private fun isJson(headers: HttpHeaders) =
        headers.getHeaderString(HttpHeaders.CONTENT_TYPE).toBaseMediaType() == MediaType.APPLICATION_JSON

    private fun String?.toBaseMediaType() = this?.substringBefore(';')?.trim()?.lowercase()

    private fun ChangeEvent.toNotificationReceived(storeOutcome: StoreOutcome) = NotificationReceived(
        channel = channel,
        mainResourceUrl = mainResourceUrl,
        resource = resource,
        resourceUrl = resourceUrl,
        action = action,
        creationDateTime = creationDateTime,
        storeOutcome = storeOutcome
    )
}
