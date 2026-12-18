/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.json.Json
import jakarta.json.JsonObject
import jakarta.json.JsonValue
import jakarta.ws.rs.core.HttpHeaders
import nl.info.zac.configuration.ConfigurationService.Companion.ENV_VAR_ZGW_API_CLIENT_MP_REST_URL
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.inbox.DeliveryIdentity
import nl.info.zac.notification.inbox.NotificationForm
import nl.info.zac.notification.inbox.changeKey
import nl.info.zac.notification.inbox.unpairedChangeKey
import nl.info.zac.notification.log.CloudEventEvent.CloudEventOfUnknownTypeIgnored
import nl.info.zac.notification.log.CloudEventEvent.CloudEventWithoutResourceUrlIgnored
import nl.info.zac.time.ZacTime
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.net.URI
import java.net.URISyntaxException
import java.time.ZonedDateTime
import java.util.Optional

/**
 * Reads an NL GOV CloudEvent of specversion 1.0 into a [ChangeEvent], in structured mode (the whole event is the
 * JSON body) and in binary mode (the attributes are `ce-` headers and the body is the data).
 *
 * Open Notificaties puts only the UUID of the resource in `subject`, so the resource URL is the `dataref`, else
 * `data.resourceUrl`, else it is derived from the subject and the base URL of the API of that resource in the
 * configuration of ZAC.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class CloudEventReader @Inject constructor(
    @ConfigProperty(name = ENV_VAR_ZGW_API_CLIENT_MP_REST_URL)
    private val zgwApiBaseUrl: String,

    @ConfigProperty(name = "OBJECTS_API_CLIENT_MP_REST_URL")
    private val objectsApiBaseUrl: Optional<String>
) {
    companion object {
        private val LOG = ZacLogger.getLogger(CloudEventReader::class)

        private const val SPEC_VERSION = "1.0"
        private const val TYPE_PREFIX = "nl.overheid."
        private const val TYPE_CODE_COUNT = 3
        private const val BINARY_ATTRIBUTE_HEADER_PREFIX = "ce-"
        private val BINARY_ATTRIBUTES = listOf("specversion", "id", "source", "type", "subject", "time", "dataref")
        private val DATA_FIELDS_THAT_ARE_NO_KENMERKEN = setOf("hoofdObject", "resourceUrl")
        private const val STORED_VALUE_MAX_LENGTH = 1000

        /**
         * The `source` and `id` are the unique index of the stored notifications, whose entries PostgreSQL limits to
         * 2704 bytes, so together they must stay below that in their longest UTF-8 encoding.
         */
        private const val DELIVERY_IDENTITY_MAX_BYTES = 1000

        private val ZGW_RESOURCE_PATHS = mapOf(
            Resource.ZAAK to "zaken/api/v1/zaken",
            Resource.STATUS to "zaken/api/v1/statussen",
            Resource.ROL to "zaken/api/v1/rollen",
            Resource.RESULTAAT to "zaken/api/v1/resultaten",
            Resource.ZAAKOBJECT to "zaken/api/v1/zaakobjecten",
            Resource.ZAAKINFORMATIEOBJECT to "zaken/api/v1/zaakinformatieobjecten",
            Resource.KLANTCONTACT to "zaken/api/v1/klantcontacten",
            Resource.INFORMATIEOBJECT to "documenten/api/v1/enkelvoudiginformatieobjecten",
            Resource.GEBRUIKSRECHTEN to "documenten/api/v1/gebruiksrechten",
            Resource.BESLUIT to "besluiten/api/v1/besluiten",
            Resource.BESLUITINFORMATIEOBJECT to "besluiten/api/v1/besluitinformatieobjecten",
            Resource.ZAAKTYPE to "catalogi/api/v1/zaaktypen",
            Resource.BESLUITTYPE to "catalogi/api/v1/besluittypen",
            Resource.INFORMATIEOBJECTTYPE to "catalogi/api/v1/informatieobjecttypen"
        )

        /**
         * Resources that the Zaken API nests under their zaak, the main resource.
         */
        private val NESTED_RESOURCE_PATHS = mapOf(
            Resource.ZAAKEIGENSCHAP to "zaakeigenschappen",
            Resource.ZAAKBESLUIT to "besluiten"
        )
        private const val OBJECTS_PATH = "api/v2/objects"
    }

    fun isBinary(headers: HttpHeaders) = headers.getHeaderString(BINARY_ATTRIBUTE_HEADER_PREFIX + "specversion") != null

    fun readStructured(event: JsonObject): NotificationReadResult = read(event)

    /**
     * Turns the `ce-` headers and the body into the structured form, so that both modes are read the same way.
     */
    fun readBinary(headers: HttpHeaders, data: JsonObject?): NotificationReadResult {
        val event = Json.createObjectBuilder()
        BINARY_ATTRIBUTES.forEach { attribute ->
            headers.getHeaderString(BINARY_ATTRIBUTE_HEADER_PREFIX + attribute)?.let { event.add(attribute, it) }
        }
        data?.let { event.add("data", it) }
        return read(event.build())
    }

    private fun read(event: JsonObject): NotificationReadResult {
        val attributeReader = JsonFieldReader(event)
        val data = dataObject(event, attributeReader)
        val dataReader = JsonFieldReader(data, namePrefix = "data.")
        val attributes = CloudEventAttributes.read(attributeReader, dataReader, data)
        return if (attributes == null) {
            NotificationReadResult.Invalid(attributeReader.invalidParams + dataReader.invalidParams)
        } else {
            toReadResult(attributes)
        }
    }

    private fun toReadResult(attributes: CloudEventAttributes): NotificationReadResult {
        val codes = TypeCodes.of(attributes.type)
        return when {
            codes == null -> NotificationReadResult.NotHandled
            codes.channel == Channel.TEST -> NotificationReadResult.TestNotification
            attributes.mainResourceUrl == null && codes.resource != codes.channel.resourceType ->
                NotificationReadResult.Invalid(
                    listOf(InvalidParam("data.hoofdObject", InvalidParamCode.REQUIRED, "This field is required."))
                )
            attributes.isResourceUrlDerivedFromSubject() && attributes.subject?.isUriPathSegment() == false &&
                resourceCollectionUrl(codes.resource, attributes.mainResourceUrl) != null ->
                invalidSubject("This field must be usable as a segment of a URL path.")
            else -> when (val resourceUrl = resourceUrl(codes, attributes)) {
                null -> NotificationReadResult.NotHandled.also { LOG.warning(CloudEventWithoutResourceUrlIgnored(attributes.type)) }
                else -> if (resourceUrl.toString().characterCount() > STORED_VALUE_MAX_LENGTH) {
                    invalidSubject("The resource URL derived from this field has more than $STORED_VALUE_MAX_LENGTH characters.")
                } else {
                    toValid(codes, attributes, resourceUrl)
                }
            }
        }
    }

    /**
     * The `dataref` and `data.resourceUrl` are checked when they are read, so a resource URL that is not valid was
     * derived from the `subject`.
     */
    private fun invalidSubject(reason: String) =
        NotificationReadResult.Invalid(listOf(InvalidParam("subject", InvalidParamCode.INVALID, reason)))

    private fun resourceUrl(codes: TypeCodes, attributes: CloudEventAttributes): URI? =
        attributes.dataRef
            ?: attributes.dataResourceUrl
            ?: attributes.subject?.let { subject ->
                resourceCollectionUrl(codes.resource, attributes.mainResourceUrl)?.let { URI("$it/$subject") }
            }

    /**
     * A change of the main resource itself may leave out `hoofdObject`; then it is the resource. A CloudEvent without
     * `time` gets the time of receipt, which is not the time of the change, so it is never paired as a twin.
     */
    private fun toValid(codes: TypeCodes, attributes: CloudEventAttributes, resourceUrl: URI): NotificationReadResult.Valid {
        val identity = attributes.identity()
        val changeEvent = ChangeEvent(
            channel = codes.channel,
            mainResourceUrl = attributes.mainResourceUrl ?: resourceUrl,
            resource = codes.resource,
            resourceUrl = resourceUrl,
            action = codes.action,
            creationDateTime = attributes.time ?: ZacTime.now(),
            properties = attributes.kenmerken
        )
        return NotificationReadResult.Valid(
            identity = identity,
            changeEvent = changeEvent,
            changeKey = if (attributes.time == null) identity.unpairedChangeKey() else changeEvent.changeKey(),
            resourceUrlField = attributes.resourceUrlField(),
            mainResourceUrlField = if (attributes.mainResourceUrl == null) attributes.resourceUrlField() else "data.hoofdObject"
        )
    }

    private fun dataObject(event: JsonObject, attributeReader: JsonFieldReader): JsonObject =
        when (val data = event["data"]) {
            null, JsonValue.NULL -> JsonValue.EMPTY_JSON_OBJECT
            is JsonObject -> data
            else -> JsonValue.EMPTY_JSON_OBJECT.also { attributeReader.invalid("data", "Expected a JSON object.") }
        }

    private fun resourceCollectionUrl(resource: Resource, mainResourceUrl: URI?): String? =
        when (resource) {
            in NESTED_RESOURCE_PATHS -> mainResourceUrl?.let { "${it.toString().trimEnd('/')}/${NESTED_RESOURCE_PATHS[resource]}" }
            Resource.OBJECT -> objectsApiBaseUrl.orElse(null)?.let { "${it.withTrailingSlash()}$OBJECTS_PATH" }
            else -> ZGW_RESOURCE_PATHS[resource]?.let { "${zgwApiBaseUrl.withTrailingSlash()}$it" }
        }

    private fun String.withTrailingSlash() = if (endsWith('/')) this else "$this/"

    @Suppress("LongParameterList")
    private class CloudEventAttributes(
        val id: String,
        val source: String,
        val type: String,
        val subject: String?,
        val time: ZonedDateTime?,
        val dataRef: URI?,
        val mainResourceUrl: URI?,
        val dataResourceUrl: URI?,
        val kenmerken: Map<String, String>
    ) {
        companion object {
            /**
             * Reads the attributes, or gives `null` when one is missing or not valid; the readers then hold why.
             */
            fun read(attributeReader: JsonFieldReader, dataReader: JsonFieldReader, data: JsonObject): CloudEventAttributes? {
                val specVersion = attributeReader.requiredString("specversion")
                val id = attributeReader.requiredString("id", maxBytes = DELIVERY_IDENTITY_MAX_BYTES)
                val source = attributeReader.requiredString("source", maxBytes = DELIVERY_IDENTITY_MAX_BYTES)
                val type = attributeReader.requiredString("type")
                val subject = attributeReader.optionalString("subject")
                val time = attributeReader.optionalDateTime("time")
                val dataRef = attributeReader.optionalUri("dataref", maxLength = STORED_VALUE_MAX_LENGTH)
                val mainResourceUrl = dataReader.optionalUri("hoofdObject", maxLength = STORED_VALUE_MAX_LENGTH)
                val dataResourceUrl = dataReader.optionalUri("resourceUrl", maxLength = STORED_VALUE_MAX_LENGTH)
                val kenmerken = readKenmerken(data, attributeReader, dataReader)
                if (specVersion != null && specVersion != SPEC_VERSION) {
                    attributeReader.invalid("specversion", "Only CloudEvents of specversion $SPEC_VERSION are supported.")
                }
                val hasInvalidParams = attributeReader.invalidParams.isNotEmpty() || dataReader.invalidParams.isNotEmpty()
                return when {
                    hasInvalidParams || id == null || source == null || type == null -> null
                    else -> CloudEventAttributes(
                        id = id,
                        source = source,
                        type = type,
                        subject = subject,
                        time = time,
                        dataRef = dataRef,
                        mainResourceUrl = mainResourceUrl,
                        dataResourceUrl = dataResourceUrl,
                        kenmerken = kenmerken
                    )
                }
            }

            /**
             * The string, number and boolean fields of the data, as text, with the same rules for their length and
             * their characters as the kenmerken of a classic notification. An object or an array is left out. A name
             * that cannot be stored is not repeated in the error.
             */
            private fun readKenmerken(
                data: JsonObject,
                attributeReader: JsonFieldReader,
                dataReader: JsonFieldReader
            ): Map<String, String> =
                (data - DATA_FIELDS_THAT_ARE_NO_KENMERKEN)
                    .mapNotNull { (name, value) ->
                        value.toScalarText()?.let { text ->
                            when {
                                !name.isStorableText() ->
                                    attributeReader.invalid("data", "Ensure every field name is $STORABLE_TEXT.")
                                text.isEmpty() || text.characterCount() > STORED_VALUE_MAX_LENGTH ->
                                    dataReader.invalid(name, "Ensure this field has 1 to $STORED_VALUE_MAX_LENGTH characters.")
                                !text.isStorableText() -> dataReader.invalid(name, "Ensure this field is $STORABLE_TEXT.")
                                else -> name to text
                            }
                        }
                    }
                    .toMap()
        }

        fun identity() = DeliveryIdentity(source = source, messageId = id, form = NotificationForm.CLOUDEVENT)

        fun isResourceUrlDerivedFromSubject() = dataRef == null && dataResourceUrl == null

        fun resourceUrlField() = when {
            dataRef != null -> "dataref"
            dataResourceUrl != null -> "data.resourceUrl"
            else -> "subject"
        }
    }

    /**
     * The codes in a type `nl.overheid.<kanaal>.<resource>.<actie>`. A type of another form is logged as unknown here;
     * a code that ZAC does not know is logged by the adapter of that code.
     */
    private data class TypeCodes(val channel: Channel, val resource: Resource, val action: Action) {
        companion object {
            fun of(type: String): TypeCodes? {
                val codes = codesOf(type) ?: return null.also { LOG.warning(CloudEventOfUnknownTypeIgnored(type)) }
                val channel = Channel.Adapter().adaptFromJson(codes[0])
                val resource = Resource.Adapter().adaptFromJson(codes[1])
                val action = Action.Adapter().adaptFromJson(codes[2])
                return if (channel != null && resource != null && action != null) {
                    TypeCodes(channel, resource, action)
                } else {
                    null
                }
            }

            private fun codesOf(type: String): List<String>? =
                type.takeIf { it.startsWith(TYPE_PREFIX) }?.removePrefix(TYPE_PREFIX)?.split('.')
                    ?.takeIf { it.size == TYPE_CODE_COUNT }
        }
    }
}

private val URI_PATH_SEGMENT_DELIMITERS = setOf('/', '?', '#')
private val URI_DOT_SEGMENTS = setOf(".", "..")

private fun String.isUriPathSegment() =
    this !in URI_DOT_SEGMENTS &&
        none { it in URI_PATH_SEGMENT_DELIMITERS } &&
        try {
            URI("https://example.com/$this")
            true
        } catch (_: URISyntaxException) {
            false
        }
