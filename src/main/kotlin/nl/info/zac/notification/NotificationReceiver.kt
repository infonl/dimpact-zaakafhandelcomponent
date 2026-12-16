/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.inject.Singleton
import jakarta.json.Json
import jakarta.json.JsonException
import jakarta.json.JsonObject
import jakarta.json.JsonString
import jakarta.json.JsonValue
import jakarta.json.bind.JsonbBuilder
import jakarta.json.bind.JsonbConfig
import jakarta.json.bind.JsonbException
import jakarta.servlet.http.HttpSession
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.Context
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import nl.info.zac.authentication.ActiveSession
import nl.info.zac.authentication.setFunctioneelGebruiker
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.notification.log.MalformedNotificationRejected
import nl.info.zac.notification.log.NotificationDuplicateIgnored
import nl.info.zac.notification.log.NotificationHandlingFailed
import nl.info.zac.notification.log.NotificationInProgressDeferred
import nl.info.zac.notification.log.NotificationReceived
import nl.info.zac.notification.log.TestNotificationReceived
import nl.info.zac.time.NotificationDateTimeAdapter
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.io.StringReader

/**
 * Provides REST endpoints for receiving notifications about events that ZAC needs to know about
 * so that it can take appropriate action.
 */
@Path("notificaties")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Singleton
@NoArgConstructor
@AllOpen
@Suppress("TooManyFunctions")
class NotificationReceiver @Inject constructor(
    private val changeEventHandlers: ChangeEventHandlers,

    @ConfigProperty(name = "OPEN_NOTIFICATIONS_API_SECRET_KEY")
    private val secret: String,

    @ActiveSession
    private val httpSession: Instance<HttpSession>,
    private val receivedNotificationStore: ReceivedNotificationStore
) {
    companion object {
        private val LOG = ZacLogger.getLogger(NotificationReceiver::class)
        private val REQUIRED_FIELDS = listOf("kanaal", "hoofdObject", "resource", "resourceUrl", "actie", "aanmaakdatum")
        private val CODE_FIELDS = listOf("kanaal", "resource", "actie")

        private val JSONB = JsonbBuilder.create(JsonbConfig().withAdapters(NotificationDateTimeAdapter()))
    }

    /**
     * Reads the notification itself, so that a body that is not a valid notification gets a 400 without the
     * details of the exception. A notification with a kanaal, resource or actie that ZAC does not know is valid:
     * it gets a 204 and is not handled.
     */
    @POST
    fun notificatieReceive(@Context headers: HttpHeaders, body: String): Response {
        if (!isAuthenticated(headers)) {
            return Response.noContent().status(Response.Status.FORBIDDEN).build()
        }
        val json = readJsonObject(body)?.takeIf(::hasRequiredFields)
        return when {
            json == null -> rejectMalformedNotification()
            hasUnknownCode(json) -> Response.noContent().build()
            else -> readNotification(body)?.takeIf { it.hasRequiredFields() }?.let { notificatieReceive(headers, it) }
                ?: rejectMalformedNotification()
        }
    }

    private fun rejectMalformedNotification(): Response {
        LOG.warning(MalformedNotificationRejected)
        return Response.status(Response.Status.BAD_REQUEST).build()
    }

    fun notificatieReceive(headers: HttpHeaders, notification: Notification): Response {
        if (!isAuthenticated(headers)) {
            return Response.noContent().status(Response.Status.FORBIDDEN).build()
        }
        setFunctioneelGebruiker(httpSession.get())
        LOG.info(notification.toNotificationReceived())
        return when (receivedNotificationStore.register(notification)) {
            NotificationReceipt.FIRST -> handleFirstReceipt(notification)
            NotificationReceipt.IN_PROGRESS -> {
                LOG.info(
                    NotificationInProgressDeferred(notification.channel, notification.resourceUrl, notification.action)
                )
                Response.status(Response.Status.SERVICE_UNAVAILABLE).build()
            }
            NotificationReceipt.HANDLED -> {
                LOG.info(
                    NotificationDuplicateIgnored(notification.channel, notification.resourceUrl, notification.action)
                )
                Response.noContent().build()
            }
        }
    }

    /**
     * When the handling fails, the store forgets the notification, so that the next delivery of it is handled. A failed
     * productaanvraag answers 500 whatever its exception, which the exception mapper could turn into a 400 that tells
     * Open Notificaties that the notification itself is wrong.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun handleFirstReceipt(notification: Notification): Response {
        val isHandled = try {
            handleNotification(notification)
        } catch (runtimeException: RuntimeException) {
            receivedNotificationStore.forget(notification)
            throw runtimeException
        }
        if (!isHandled) {
            receivedNotificationStore.forget(notification)
            return Response.serverError().build()
        }
        receivedNotificationStore.markHandled(notification)
        return Response.noContent().build()
    }

    private fun readJsonObject(body: String): JsonObject? =
        try {
            Json.createReader(StringReader(body)).use { it.readObject() }
        } catch (_: JsonException) {
            null
        }

    private fun hasRequiredFields(json: JsonObject) =
        REQUIRED_FIELDS.all { json[it].let { value -> value != null && value != JsonValue.NULL } } &&
            CODE_FIELDS.all { json[it] is JsonString }

    /**
     * The adapters of the codes log each code that ZAC does not know.
     */
    private fun hasUnknownCode(json: JsonObject) =
        Channel.Adapter().adaptFromJson(json.getString("kanaal")) == null ||
            Resource.Adapter().adaptFromJson(json.getString("resource")) == null ||
            Action.Adapter().adaptFromJson(json.getString("actie")) == null

    private fun readNotification(body: String): Notification? =
        try {
            JSONB.fromJson(body, Notification::class.java)
        } catch (_: JsonbException) {
            null
        } catch (_: JsonException) {
            null
        }

    private fun isAuthenticated(headers: HttpHeaders) = secret == headers.getHeaderString(HttpHeaders.AUTHORIZATION)

    /**
     * Runs every handler, also when an earlier one failed. Only a failure of the productaanvraag handler reaches Open
     * Notificaties, so that it delivers the notification again.
     *
     * @return `false` when the productaanvraag handler failed
     */
    @Suppress("TooGenericExceptionCaught")
    private fun handleNotification(notification: Notification): Boolean {
        if (notification.channel == Channel.TEST) {
            LOG.info(TestNotificationReceived)
        }
        val changeEvent = notification.toChangeEvent()
        val productaanvraagFailures = changeEventHandlers.applyingTo(changeEvent).mapNotNull { handler ->
            try {
                handler.handle(changeEvent)
                null
            } catch (runtimeException: RuntimeException) {
                warning(handler.name, changeEvent, runtimeException)
                runtimeException.takeIf { handler.name == ChangeEventHandlerName.PRODUCTAANVRAAG }
            }
        }
        return productaanvraagFailures.isEmpty()
    }

    private fun warning(handler: ChangeEventHandlerName, changeEvent: ChangeEvent, runtimeException: RuntimeException) =
        LOG.warning(
            NotificationHandlingFailed(
                handler = handler.code,
                channel = changeEvent.channel,
                resource = changeEvent.resource,
                resourceUrl = changeEvent.resourceUrl,
                action = changeEvent.action
            ),
            runtimeException
        )

    private fun Notification.toNotificationReceived() = NotificationReceived(
        channel = channel,
        mainResourceUrl = mainResourceUrl,
        resource = resource,
        resourceUrl = resourceUrl,
        action = action,
        creationDateTime = creationDateTime
    )
}
