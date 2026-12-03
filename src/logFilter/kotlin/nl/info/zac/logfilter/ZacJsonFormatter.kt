/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.logfilter

import org.jboss.logmanager.formatters.JsonFormatter
import org.jboss.logmanager.formatters.StructuredFormatter.Generator
import java.io.Writer

/**
 * Must be the same separator as `EVENT_FIELD_SEPARATOR` of `ZacLogger`, which this module cannot depend on.
 */
private const val KEY_SEPARATOR = '.'

/**
 * The JSON formatter of WildFly, but it writes an MDC entry whose key has a dot, such as `MailSendCompleted.recipient`,
 * as a field of a nested object: `"MailSendCompleted": {"recipient": …}`. When all keys of an object are numbers,
 * such as `MailSendCompleted.0.recipient` and `MailSendCompleted.1.recipient`, it writes a list of objects instead.
 *
 * The MDC itself stays a map of texts, so the `PersonalDataMaskingLogFilter` masks the values before this formatter
 * writes them.
 *
 * WildFly loads this class from the `nl.info.zac.logfilter` module, not from the ZAC deployment.
 */
class ZacJsonFormatter : JsonFormatter() {
    override fun createGenerator(writer: Writer): Generator = NestingGenerator(super.createGenerator(writer))

    /**
     * Writes the MDC entries whose key has a [KEY_SEPARATOR] as nested objects, or as a list of objects when all keys
     * of an object are numbers, and leaves all other output to [generator].
     */
    // Every function returns this generator: StructuredFormatter chains its calls on the generator that begin()
    // returns, so a call that returns the wrapped generator would bypass this one.
    @Suppress("TooManyFunctions")
    private class NestingGenerator(private val generator: Generator) : Generator {
        override fun begin(): Generator = apply { generator.begin() }

        override fun add(key: String, value: Int): Generator = apply { generator.add(key, value) }

        override fun add(key: String, value: Long): Generator = apply { generator.add(key, value) }

        override fun add(key: String, value: Map<String, *>?): Generator = apply {
            if (value == null || value.keys.none { it.contains(KEY_SEPARATOR) }) {
                generator.add(key, value)
            } else {
                generator.startObject(key)
                writeFields(value.toTree())
                generator.endObject()
            }
        }

        override fun add(key: String, value: String?): Generator = apply { generator.add(key, value) }

        override fun addMetaData(metaData: Map<String, String>?): Generator = apply { generator.addMetaData(metaData) }

        override fun startObject(key: String?): Generator = apply { generator.startObject(key) }

        override fun endObject(): Generator = apply { generator.endObject() }

        override fun startArray(key: String?): Generator = apply { generator.startArray(key) }

        override fun endArray(): Generator = apply { generator.endArray() }

        override fun addAttribute(name: String, value: Int): Generator = apply { generator.addAttribute(name, value) }

        override fun addAttribute(name: String, value: String?): Generator =
            apply { generator.addAttribute(name, value) }

        override fun end(): Generator = apply { generator.end() }

        override fun wrapArrays(): Boolean = generator.wrapArrays()

        private fun writeFields(fields: Map<String, Any?>) =
            fields.forEach { (key, value) -> writeValue(key, value) }

        @Suppress("UNCHECKED_CAST")
        private fun writeValue(key: String?, value: Any?) {
            when (value) {
                is Map<*, *> -> {
                    val fields = value as Map<String, Any?>
                    if (fields.keys.all { it.isIndex() }) {
                        generator.startArray(key)
                        fields.entries.sortedBy { it.key.toInt() }.forEach { writeValue(null, it.value) }
                        generator.endArray()
                    } else {
                        generator.startObject(key)
                        writeFields(fields)
                        generator.endObject()
                    }
                }
                else -> generator.add(key, value?.toString())
            }
        }
    }
}

private fun String.isIndex() = isNotEmpty() && all { it.isDigit() }

/**
 * The entries as a tree of maps, split on [KEY_SEPARATOR]. A key that is also the start of another key, such as
 * `FakeEvent` and `FakeEvent.groupId`, cannot be both a value and an object, so both keep their full key at the top and
 * no value is lost.
 */
@Suppress("UNCHECKED_CAST")
private fun Map<String, *>.toTree(): Map<String, Any?> {
    val keysOfValueAndObject = keys.filter { key ->
        keys.any { otherKey -> otherKey.startsWith("$key$KEY_SEPARATOR") || key.startsWith("$otherKey$KEY_SEPARATOR") }
    }.toSet()
    val tree = LinkedHashMap<String, Any?>()
    forEach { (key, value) ->
        if (key in keysOfValueAndObject) {
            tree[key] = value
        } else {
            val path = key.split(KEY_SEPARATOR)
            path.dropLast(1)
                .fold(tree as MutableMap<String, Any?>) { node, name ->
                    node.getOrPut(name) { LinkedHashMap<String, Any?>() } as MutableMap<String, Any?>
                }[path.last()] = value
        }
    }
    return tree
}
