/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.logfilter

import org.jboss.logmanager.ExtLogRecord
import java.util.logging.Filter
import java.util.logging.LogRecord
import java.util.logging.SimpleFormatter

/**
 * WildFly logging filter that masks personal data in the message, the exception, the MDC fields and the fields of a
 * [ZacLogRecord] of every log record that reaches the log handler that it is attached to.
 *
 * WildFly loads this class from the `nl.info.zac.logfilter` module, not from the ZAC deployment.
 */
class PersonalDataMaskingLogFilter : Filter {
    private val simpleFormatter = SimpleFormatter()

    @Suppress("TooGenericExceptionCaught")
    override fun isLoggable(record: LogRecord): Boolean {
        try {
            record.maskPersonalData()
        } catch (runtimeException: RuntimeException) {
            // WildFly drops a log record without any report when its filter throws an exception
            record.withholdContent(runtimeException)
        }
        return true
    }

    private fun LogRecord.maskPersonalData() {
        if (this is ExtLogRecord) {
            formattedMessage?.maskPersonalData()?.let { maskedMessage ->
                // A record that is logged through the java.util.logging API, for example with a message supplier,
                // is a WrappedExtLogRecord, which reads its message and parameters from the original record.
                message = maskedMessage
                parameters = null
                setMessage(maskedMessage, ExtLogRecord.FormatStyle.NO_FORMAT)
            }
            setMdc(mdcCopy.mapValues { (_, value) -> value?.maskPersonalData() })
            if (this is ZacLogRecord) {
                fields = fields.mapValues { (_, value) -> value.maskPersonalDataOfValue() }
            }
        } else {
            message = simpleFormatter.formatMessage(this)?.maskPersonalData()
            parameters = null
        }
        thrown = thrown?.maskPersonalData()
    }

    private fun LogRecord.withholdContent(runtimeException: RuntimeException) {
        val withheldMessage = "The content of this log record is not logged, because masking its personal data failed " +
            "with ${runtimeException.javaClass.name}"
        message = withheldMessage
        parameters = null
        if (this is ExtLogRecord) {
            setMessage(withheldMessage, ExtLogRecord.FormatStyle.NO_FORMAT)
            setMdc(emptyMap<String, String>())
            if (this is ZacLogRecord) {
                fields = emptyMap()
            }
        }
        thrown = null
    }
}

/**
 * The value with personal data masked in every text in it, also in the names and values of a nested map, in a nested
 * list and in a number, which stays a number when it has no personal data.
 */
private fun Any?.maskPersonalDataOfValue(): Any? =
    when (this) {
        is String -> maskPersonalData()
        is Number -> toString().let { text -> text.maskPersonalData().takeIf { it != text } ?: this }
        is Map<*, *> -> entries.associate { (name, value) ->
            name.toString().maskPersonalData() to value.maskPersonalDataOfValue()
        }
        is Iterable<*> -> map { it.maskPersonalDataOfValue() }
        else -> this
    }
