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
import nl.info.zac.notification.inbox.NotificationForm
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotificationRepository
import nl.info.zac.notification.inbox.StoreOutcome
import nl.info.zac.notification.inbox.deliveryIdentity
import nl.info.zac.notification.intake.ClassicNotificationReader
import nl.info.zac.notification.intake.CloudEventReader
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
 * It accepts a classic notification as `application/json`, and an NL GOV CloudEvent in structured mode
 * (`application/cloudevents+json`) and in binary mode (`ce-` headers with a JSON body). Batch mode is not supported.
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
    private val cloudEventReader: CloudEventReader,

    @ConfigProperty(name = "OPEN_NOTIFICATIONS_API_SECRET_KEY")
    private val secret: String
) {
    companion object {
        private val LOG = ZacLogger.getLogger(NotificationReceiver::class)
        private const val CLOUDEVENTS_JSON = "application/cloudevents+json"
    }

    @POST
    @Suppress("TooGenericExceptionCaught")
    fun notificatieReceive(@Context headers: HttpHeaders, body: String?): Response =
        try {
            when {
                !isAuthenticated(headers) -> NotificationProblems.forbidden()
                else -> when (headers.getHeaderString(HttpHeaders.CONTENT_TYPE).toBaseMediaType()) {
                    MediaType.APPLICATION_JSON -> readJsonObject(body)?.let { respondTo(read(headers, it)) }
                        ?: rejectBodyThatIsNotJson()
                    CLOUDEVENTS_JSON -> readJsonObject(body)?.let { respondTo(cloudEventReader.readStructured(it)) }
                        ?: rejectBodyThatIsNotJson()
                    else -> NotificationProblems.unsupportedMediaType()
                }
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

    /**
     * A JSON body is a classic notification, or the data of a CloudEvent in binary mode, whose attributes are headers.
     */
    private fun read(headers: HttpHeaders, json: JsonObject): NotificationReadResult =
        if (cloudEventReader.isBinary(headers)) {
            cloudEventReader.readBinary(headers, json)
        } else {
            ClassicNotificationReader.read(json)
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
        LOG.info(changeEvent.toNotificationReceived(identity.form, storeOutcome))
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

    private fun String?.toBaseMediaType() = this?.substringBefore(';')?.trim()?.lowercase()

    private fun ChangeEvent.toNotificationReceived(form: NotificationForm, storeOutcome: StoreOutcome) = NotificationReceived(
        form = form,
        channel = channel,
        mainResourceUrl = mainResourceUrl,
        resource = resource,
        resourceUrl = resourceUrl,
        action = action,
        creationDateTime = creationDateTime,
        storeOutcome = storeOutcome
    )
}
