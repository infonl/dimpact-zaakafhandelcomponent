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
import org.json.JSONObject
import java.util.logging.Level

class ZacJsonFormatterTest : BehaviorSpec({
    val zacJsonFormatter = ZacJsonFormatter().apply { metaData = "service=zac" }

    fun createExtLogRecord(mdc: Map<String, String>) =
        ExtLogRecord(Level.INFO, "Unit of work completed", ExtLogRecord.FormatStyle.NO_FORMAT, "fakeLoggerClassName")
            .apply { setMdc(mdc) }

    context("Formatting a log record") {
        given("a log record with MDC entries without a dot in their key") {
            val extLogRecord = createExtLogRecord(mapOf("event" to "FakeEvent", "zaakUuid" to "fakeZaakUuid"))

            `when`("it is formatted") {
                val json = JSONObject(zacJsonFormatter.format(extLogRecord))

                then("the MDC entries are written as fields of the mdc object, as by the JSON formatter of WildFly") {
                    json.getString("message") shouldBe "Unit of work completed"
                    json.getString("service") shouldBe "zac"
                    with(json.getJSONObject("mdc")) {
                        getString("event") shouldBe "FakeEvent"
                        getString("zaakUuid") shouldBe "fakeZaakUuid"
                    }
                }
            }
        }

        given("a log record with the fields of an event under the name of that event") {
            val extLogRecord = createExtLogRecord(
                mapOf(
                    "event" to "UnitOfWorkCompleted",
                    "durationMs" to "412",
                    "BrpPersonenQueried.queryType" to "RaadpleegMetBurgerservicenummer",
                    "BrpPersonenQueried.durationMs" to "187"
                )
            )

            `when`("it is formatted") {
                val json = JSONObject(zacJsonFormatter.format(extLogRecord))

                then("the fields of the event are written as an object named after the event") {
                    with(json.getJSONObject("mdc")) {
                        getString("durationMs") shouldBe "412"
                        with(getJSONObject("BrpPersonenQueried")) {
                            getString("queryType") shouldBe "RaadpleegMetBurgerservicenummer"
                            getString("durationMs") shouldBe "187"
                        }
                    }
                }
            }
        }

        given("a log record with the fields of an event that was logged twice, each under its index") {
            val extLogRecord = createExtLogRecord(
                mapOf(
                    "MailSendCompleted.1.recipient" to "*****",
                    "MailSendCompleted.1.outcome" to "FAILURE",
                    "MailSendCompleted.0.recipient" to "*****",
                    "MailSendCompleted.0.outcome" to "SUCCESS"
                )
            )

            `when`("it is formatted") {
                val json = JSONObject(zacJsonFormatter.format(extLogRecord))

                then("the occurrences of the event are written as a list of objects, in the order of their index") {
                    with(json.getJSONObject("mdc").getJSONArray("MailSendCompleted")) {
                        length() shouldBe 2
                        getJSONObject(0).getString("outcome") shouldBe "SUCCESS"
                        getJSONObject(1).getString("outcome") shouldBe "FAILURE"
                        getJSONObject(1).getString("recipient") shouldBe "*****"
                    }
                }
            }
        }

        given("a log record with a value under a key that another key uses as the name of an object") {
            val extLogRecord = createExtLogRecord(
                mapOf("FakeEvent.groupId" to "fakeGroupId", "FakeEvent" to "fakeValue")
            )

            `when`("it is formatted") {
                val json = JSONObject(zacJsonFormatter.format(extLogRecord))

                then("both values are written under their full key, so that neither overwrites the other") {
                    with(json.getJSONObject("mdc")) {
                        getString("FakeEvent") shouldBe "fakeValue"
                        getString("FakeEvent.groupId") shouldBe "fakeGroupId"
                    }
                }
            }
        }

        given("a log record with a BSN in the field of an event, masked by the masking filter") {
            val extLogRecord = createExtLogRecord(mapOf("FakeEvent.text" to "Persoon 999993896"))

            `when`("it is filtered and formatted") {
                PersonalDataMaskingLogFilter().isLoggable(extLogRecord)
                val formattedRecord = zacJsonFormatter.format(extLogRecord)

                then("the nested field holds the masked BSN only") {
                    formattedRecord shouldNotContain "999993896"
                    formattedRecord shouldContain "******896"
                    JSONObject(formattedRecord).getJSONObject("mdc").getJSONObject("FakeEvent")
                        .getString("text") shouldBe "Persoon ******896"
                }
            }
        }
    }
})
