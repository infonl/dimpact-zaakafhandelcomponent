/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import jakarta.json.JsonNumber
import jakarta.json.JsonObject
import jakarta.json.JsonString
import jakarta.json.JsonValue
import nl.info.zac.time.toNotificationDateTime
import java.net.URI
import java.net.URISyntaxException
import java.nio.charset.StandardCharsets
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException

/**
 * Reads the fields of a JSON object and collects an [InvalidParam] for each field that is missing or not valid, so
 * that a `400` names every invalid field at once.
 */
class JsonFieldReader(private val json: JsonObject, private val namePrefix: String = "") {
    private val collectedInvalidParams = mutableListOf<InvalidParam>()

    val invalidParams: List<InvalidParam> get() = collectedInvalidParams

    /**
     * @param maxBytes the maximum length in UTF-8 bytes, for a value in a database index, whose size is limited in bytes
     */
    fun requiredString(name: String, maxLength: Int = Int.MAX_VALUE, maxBytes: Int = Int.MAX_VALUE): String? =
        when (val value = json[name]) {
            null, JsonValue.NULL -> missing(name)
            is JsonString -> value.string.checked(name, maxLength, maxBytes)
            else -> invalid(name, "Not a valid string.")
        }

    fun optionalString(name: String, maxLength: Int = Int.MAX_VALUE): String? = when (val value = json[name]) {
        null, JsonValue.NULL -> null
        is JsonString -> value.string.checked(name, maxLength)
        else -> invalid(name, "Not a valid string.")
    }

    fun requiredUri(name: String, maxLength: Int = Int.MAX_VALUE): URI? =
        requiredString(name, maxLength)?.let { it.toAbsoluteUriOrNull() ?: invalid(name, INVALID_URL) }

    fun optionalUri(name: String, maxLength: Int = Int.MAX_VALUE): URI? =
        optionalString(name, maxLength)?.let { it.toAbsoluteUriOrNull() ?: invalid(name, INVALID_URL) }

    fun requiredDateTime(name: String): ZonedDateTime? = requiredString(name)?.let { dateTimeInRange(name, it) }

    fun optionalDateTime(name: String): ZonedDateTime? = optionalString(name)?.let { dateTimeInRange(name, it) }

    /**
     * Reads an object whose values are strings, such as `kenmerken`. A number or a boolean is read as its JSON text,
     * because Open Notificaties passes on the kenmerken as the producer sent them.
     */
    fun stringMap(name: String, maxValueLength: Int = Int.MAX_VALUE): Map<String, String> =
        when (val value = json[name]) {
            null, JsonValue.NULL -> emptyMap()
            is JsonObject -> value.toStringMap(name, maxValueLength)
            else -> emptyMap<String, String>().also { invalid(name, "Expected a dictionary of items.") }
        }

    fun invalid(name: String, reason: String): Nothing? {
        collectedInvalidParams.add(InvalidParam(namePrefix + name, InvalidParamCode.INVALID, reason))
        return null
    }

    private fun missing(name: String): Nothing? {
        collectedInvalidParams.add(InvalidParam(namePrefix + name, InvalidParamCode.REQUIRED, "This field is required."))
        return null
    }

    private fun JsonObject.toStringMap(name: String, maxValueLength: Int): Map<String, String> {
        val strings = entries.mapNotNull { (key, value) -> value.toScalarText()?.let { key to it } }.toMap()
        when {
            strings.size != size -> invalid(name, "Every value must be a string.")
            strings.values.any { it.isEmpty() || it.characterCount() > maxValueLength } ->
                invalid(name, "Every value must have 1 to $maxValueLength characters.")
            strings.any { (key, value) -> !key.isStorableText() || !value.isStorableText() } ->
                invalid(name, "Every key and value must be $STORABLE_TEXT.")
        }
        return strings
    }

    private fun String.checked(name: String, maxLength: Int, maxBytes: Int = Int.MAX_VALUE): String? = when {
        isBlank() -> invalid(name, "This field may not be blank.")
        characterCount() > maxLength -> invalid(name, "Ensure this field has no more than $maxLength characters.")
        !isStorableText() -> invalid(name, "Ensure this field is $STORABLE_TEXT.")
        utf8ByteCount() > maxBytes -> invalid(name, "Ensure this field has no more than $maxBytes bytes in UTF-8.")
        else -> this
    }
}

/**
 * The number of Unicode code points, as the `maxLength` of the OAS counts them, rather than the UTF-16 code units of
 * [String.length].
 */
internal fun String.characterCount() = codePointCount(0, length)

/**
 * Whether PostgreSQL can store the text as it is: it has no NUL character, which PostgreSQL does not allow in text or
 * JSONB, and no half of a UTF-16 surrogate pair, which has no UTF-8 encoding and would be stored as a `?`.
 */
internal fun String.isStorableText() = '\u0000' !in this && StandardCharsets.UTF_8.newEncoder().canEncode(this)

private fun String.utf8ByteCount() = toByteArray(StandardCharsets.UTF_8).size

internal const val STORABLE_TEXT = "text without NUL characters and unpaired UTF-16 surrogates"

/**
 * The years of an ISO 8601 date-time with four digits. A notification is about a change that has happened, so it has
 * no date before the common era or after the year 9999, and PostgreSQL can store every date-time in these years.
 */
private val DATE_TIME_YEARS = 1..9999

private fun JsonFieldReader.dateTimeInRange(name: String, text: String): ZonedDateTime? {
    val dateTime = text.toDateTimeOrNull() ?: return invalid(name, INVALID_DATE_TIME)
    return if (dateTime.year in DATE_TIME_YEARS) {
        dateTime
    } else {
        invalid(name, "Ensure this date-time lies in the years ${DATE_TIME_YEARS.first} to ${DATE_TIME_YEARS.last}.")
    }
}

private const val INVALID_URL = "Enter a valid URL."
private const val INVALID_DATE_TIME = "Datetime has wrong format. Use an ISO 8601 date-time with an offset."

/**
 * The text of a string, number or boolean value, or `null` for an object, an array or `null`.
 */
internal fun JsonValue.toScalarText(): String? = when (this) {
    is JsonString -> string
    is JsonNumber, JsonValue.TRUE, JsonValue.FALSE -> toString()
    else -> null
}

private fun String.toAbsoluteUriOrNull(): URI? =
    try {
        URI(this).takeIf { it.isAbsolute }
    } catch (_: URISyntaxException) {
        null
    }

private fun String.toDateTimeOrNull(): ZonedDateTime? =
    try {
        toNotificationDateTime()
    } catch (_: DateTimeParseException) {
        null
    }
