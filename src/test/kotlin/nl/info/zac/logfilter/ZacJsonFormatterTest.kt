/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.logfilter

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.jboss.logmanager.ExtLogRecord
import org.jboss.logmanager.formatters.StructuredFormatter.ExceptionOutputType
import org.json.JSONObject
import java.util.logging.Level

class ZacJsonFormatterTest : BehaviorSpec({
    val zacJsonFormatter = ZacJsonFormatter().apply { setMetaData("service=zac") }

    fun createZacLogRecord(fields: Map<String, Any?>) =
        ZacLogRecord(
            level = Level.INFO,
            message = "Unit of work completed",
            loggerName = "fakeLoggerName",
            fields = fields
        )

    context("Formatting a log record of ZAC") {
        given("a log record of ZAC with a text, a number, a boolean, null, a list and a nested object") {
            val zacLogRecord = createZacLogRecord(
                mapOf(
                    "event" to "UnitOfWorkCompleted",
                    "durationMs" to 412L,
                    "isMail" to false,
                    "zacVersion" to null,
                    "events" to listOf("MailSendCompleted"),
                    "MailSendCompleted" to mapOf("recipient" to "*****", "durationMs" to 187L)
                )
            )

            `when`("it is formatted") {
                val formattedRecord = zacJsonFormatter.format(zacLogRecord)
                val json = JSONObject(formattedRecord)

                then("the fields are written at the top of the JSON line, with their JSON types and without an MDC") {
                    json.getString("message") shouldBe "Unit of work completed"
                    json.getString("service") shouldBe "zac"
                    json.getString("event") shouldBe "UnitOfWorkCompleted"
                    json.getLong("durationMs") shouldBe 412L
                    json.getBoolean("isMail") shouldBe false
                    json.isNull("zacVersion") shouldBe true
                    json.getJSONArray("events").getString(0) shouldBe "MailSendCompleted"
                    with(json.getJSONObject("MailSendCompleted")) {
                        getString("recipient") shouldBe "*****"
                        getLong("durationMs") shouldBe 187L
                    }
                    json.has("mdc") shouldBe false
                }
            }
        }

        given("a log record of ZAC with an event that was logged twice") {
            val zacLogRecord = createZacLogRecord(
                mapOf(
                    "MailSendCompleted" to listOf(
                        mapOf("outcome" to "SUCCESS"),
                        mapOf("outcome" to "FAILURE")
                    )
                )
            )

            `when`("it is formatted") {
                val json = JSONObject(zacJsonFormatter.format(zacLogRecord))

                then("the occurrences of the event are written as a list of objects, in the order in which they were logged") {
                    with(json.getJSONArray("MailSendCompleted")) {
                        length() shouldBe 2
                        getJSONObject(0).getString("outcome") shouldBe "SUCCESS"
                        getJSONObject(1).getString("outcome") shouldBe "FAILURE"
                    }
                }
            }
        }

        given("a log record of ZAC with a text with quotes, a backslash and a line break") {
            val zacLogRecord = createZacLogRecord(mapOf("errorType" to "fake \"quoted\" \\ text\nnext line"))

            `when`("it is formatted") {
                val json = JSONObject(zacJsonFormatter.format(zacLogRecord))

                then("the text is escaped, so that the line stays valid JSON with the same text") {
                    json.getString("errorType") shouldBe "fake \"quoted\" \\ text\nnext line"
                }
            }
        }

        given("a log record of ZAC with an exception that has a cause, and the formatted exception output type") {
            val formattedExceptionJsonFormatter = ZacJsonFormatter().apply {
                setMetaData("service=zac")
                setExceptionOutputType(ExceptionOutputType.FORMATTED)
            }
            val zacLogRecord = createZacLogRecord(mapOf("event" to "UnitOfWorkCompleted")).apply {
                thrown = IllegalStateException("fakeMessage", IllegalArgumentException("fakeCauseMessage"))
            }

            `when`("it is formatted") {
                val json = JSONObject(formattedExceptionJsonFormatter.format(zacLogRecord))

                then(
                    "the stack trace is one plain text field with a line per frame and the cause, " +
                        "next to the fields of the record and without nested exception objects"
                ) {
                    with(json.getString("stackTrace")) {
                        this shouldContain "java.lang.IllegalStateException: fakeMessage\n\tat "
                        this shouldContain "\nCaused by: java.lang.IllegalArgumentException: fakeCauseMessage\n"
                        this shouldContain "\tat nl.info.zac.logfilter.ZacJsonFormatterTest"
                    }
                    json.has("exception") shouldBe false
                    json.getString("event") shouldBe "UnitOfWorkCompleted"
                }
            }
        }

        given("a log record of ZAC with a BSN in a nested field, masked by the masking filter") {
            val zacLogRecord = createZacLogRecord(mapOf("FakeEvent" to mapOf("text" to "Persoon 999993896")))

            `when`("it is filtered and formatted") {
                PersonalDataMaskingLogFilter().isLoggable(zacLogRecord)
                val formattedRecord = zacJsonFormatter.format(zacLogRecord)

                then("the nested field holds the masked BSN only") {
                    formattedRecord shouldNotContain "999993896"
                    formattedRecord shouldContain "******896"
                    JSONObject(formattedRecord).getJSONObject("FakeEvent").getString("text") shouldBe "Persoon ******896"
                }
            }
        }
    }

    context("Formatting a log record that is not of ZAC") {
        given("a log record of WildFly with an MDC entry") {
            val extLogRecord = ExtLogRecord(
                Level.INFO,
                "fakeMessage",
                ExtLogRecord.FormatStyle.NO_FORMAT,
                "fakeLoggerClassName"
            ).apply { setMdc(mapOf("fakeKey" to "fakeValue")) }

            `when`("it is formatted") {
                val json = JSONObject(zacJsonFormatter.format(extLogRecord))

                then("it is written as by the JSON formatter of WildFly") {
                    json.getString("message") shouldBe "fakeMessage"
                    json.getString("service") shouldBe "zac"
                    json.getJSONObject("mdc").getString("fakeKey") shouldBe "fakeValue"
                }
            }
        }
    }
})
