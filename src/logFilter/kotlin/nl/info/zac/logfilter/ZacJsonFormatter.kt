/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.logfilter

import org.jboss.logmanager.ExtFormatter
import org.jboss.logmanager.ExtLogRecord
import org.jboss.logmanager.formatters.JsonFormatter
import org.jboss.logmanager.formatters.StructuredFormatter.ExceptionOutputType

private const val EMPTY_MDC = "\"mdc\":{},"
private const val HEXADECIMAL_RADIX = 16
private const val UNICODE_ESCAPE_DIGITS = 4

/**
 * The JSON formatter of WildFly, which also writes the fields of a [ZacLogRecord] at the top of the JSON line, with
 * their JSON types: `"durationMs":412`, `"isMail":false`, `"zaakUuid":null`, and a map as a nested object. ZAC does
 * not use the MDC, so the formatter leaves out an empty `mdc`.
 *
 * WildFly sets the properties of the formatter, such as [setMetaData], from the configuration of the custom formatter,
 * and loads this class from the `nl.info.zac.logfilter` module, not from the ZAC deployment.
 */
class ZacJsonFormatter : ExtFormatter() {
    private val jsonFormatter = JsonFormatter()

    fun setPrettyPrint(prettyPrint: Boolean) = jsonFormatter.setPrettyPrint(prettyPrint)

    fun setMetaData(metaData: String) = jsonFormatter.setMetaData(metaData)

    fun setExceptionOutputType(exceptionOutputType: ExceptionOutputType) =
        jsonFormatter.setExceptionOutputType(exceptionOutputType)

    override fun isCallerCalculationRequired() = jsonFormatter.isCallerCalculationRequired

    override fun format(record: ExtLogRecord): String {
        val line = jsonFormatter.format(record).replaceFirst(EMPTY_MDC, "")
        val fields = (record as? ZacLogRecord)?.fields
        if (fields.isNullOrEmpty()) return line
        val closingBraceIndex = line.lastIndexOf('}')
        return buildString {
            append(line, 0, closingBraceIndex)
            fields.forEach { (name, value) ->
                append(',')
                appendJsonString(name)
                append(':')
                appendJsonValue(value)
            }
            append(line, closingBraceIndex, line.length)
        }
    }
}

private fun StringBuilder.appendJsonValue(value: Any?) {
    when (value) {
        null -> append("null")
        is Boolean -> append(value)
        is Int, is Long, is Short, is Byte -> append(value)
        is Number -> value.toDouble().let { if (it.isFinite()) append(value) else appendJsonString(value.toString()) }
        is Map<*, *> -> appendJsonObject(value)
        is Iterable<*> -> appendJsonArray(value)
        else -> appendJsonString(value.toString())
    }
}

private fun StringBuilder.appendJsonObject(map: Map<*, *>) {
    append('{')
    map.entries.forEachIndexed { index, (name, value) ->
        if (index > 0) append(',')
        appendJsonString(name.toString())
        append(':')
        appendJsonValue(value)
    }
    append('}')
}

private fun StringBuilder.appendJsonArray(values: Iterable<*>) {
    append('[')
    values.forEachIndexed { index, value ->
        if (index > 0) append(',')
        appendJsonValue(value)
    }
    append(']')
}

private fun StringBuilder.appendJsonString(text: String) {
    append('"')
    text.forEach { character ->
        when {
            character == '"' -> append("\\\"")
            character == '\\' -> append("\\\\")
            character == '\n' -> append("\\n")
            character == '\r' -> append("\\r")
            character == '\t' -> append("\\t")
            character < ' ' ->
                append("\\u").append(character.code.toString(HEXADECIMAL_RADIX).padStart(UNICODE_ESCAPE_DIGITS, '0'))
            else -> append(character)
        }
    }
    append('"')
}
