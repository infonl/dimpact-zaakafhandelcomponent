/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import jakarta.json.JsonObject
import jakarta.json.JsonString
import jakarta.json.JsonValue
import nl.info.zac.notification.toNotificationDateTime
import java.net.URI
import java.net.URISyntaxException
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException

/**
 * Reads the fields of a JSON object and collects an [InvalidParam] for each field that is missing or not valid, so
 * that a `400` names every invalid field at once.
 */
class JsonFieldReader(private val json: JsonObject, private val namePrefix: String = "") {
    private val collectedInvalidParams = mutableListOf<InvalidParam>()

    val invalidParams: List<InvalidParam> get() = collectedInvalidParams

    fun requiredString(name: String): String? = when (val value = json[name]) {
        null, JsonValue.NULL -> missing(name)
        is JsonString -> value.string.ifBlank { invalid(name, "This field may not be blank.") }
        else -> invalid(name, "Not a valid string.")
    }

    fun optionalString(name: String): String? = when (val value = json[name]) {
        null, JsonValue.NULL -> null
        is JsonString -> value.string.ifBlank { invalid(name, "This field may not be blank.") }
        else -> invalid(name, "Not a valid string.")
    }

    fun requiredUri(name: String): URI? =
        requiredString(name)?.let { it.toAbsoluteUriOrNull() ?: invalid(name, INVALID_URL) }

    fun optionalUri(name: String): URI? =
        optionalString(name)?.let { it.toAbsoluteUriOrNull() ?: invalid(name, INVALID_URL) }

    fun requiredDateTime(name: String): ZonedDateTime? =
        requiredString(name)?.let { it.toDateTimeOrNull() ?: invalid(name, INVALID_DATE_TIME) }

    fun optionalDateTime(name: String): ZonedDateTime? =
        optionalString(name)?.let { it.toDateTimeOrNull() ?: invalid(name, INVALID_DATE_TIME) }

    /**
     * Reads an object whose values are strings, such as `kenmerken`. Values that are not strings are skipped
     * by [lenientStrings]; otherwise they make the field invalid.
     */
    fun stringMap(name: String, lenientStrings: Boolean = false): Map<String, String> =
        when (val value = json[name]) {
            null, JsonValue.NULL -> emptyMap()
            is JsonObject -> value.toStringMap(name, lenientStrings)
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

    private fun JsonObject.toStringMap(name: String, lenientStrings: Boolean): Map<String, String> {
        val strings = entries.filter { it.value is JsonString }.associate { it.key to (it.value as JsonString).string }
        if (!lenientStrings && strings.size != size) {
            invalid(name, "Every value must be a string.")
        }
        return strings
    }
}

private const val INVALID_URL = "Enter a valid URL."
private const val INVALID_DATE_TIME = "Datetime has wrong format. Use an ISO 8601 date-time with an offset."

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
