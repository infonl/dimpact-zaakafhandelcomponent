/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.detekt

import dev.detekt.api.Config
import dev.detekt.test.lintWithContext
import dev.detekt.test.utils.createEnvironment
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize

class LogEventDescriptionNotFixedTextTest : BehaviorSpec({
    val environment = createEnvironment()
    val rule = LogEventDescriptionNotFixedText(Config.empty)

    fun lint(code: String) = rule.lintWithContext(environment, code, LOG_EVENT_STUB)

    context("The description of a log event") {
        given("an event with a literal description") {
            val code = """
                import nl.info.zac.log.LogEvent

                class ZaakAssigned(val zaakUuid: String) : LogEvent("Zaak assigned")
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports nothing") {
                    findings.shouldBeEmpty()
                }
            }
        }

        given("an event with a description of concatenated literals") {
            val code = """
                import nl.info.zac.log.LogEvent

                object ZaakAssigned : LogEvent("Zaak assigned " + "to a group")
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports nothing, because the description is still fixed text") {
                    findings.shouldBeEmpty()
                }
            }
        }

        given("an event that puts a value in its description with a string template") {
            val code = """
                import nl.info.zac.log.LogEvent

                class ZaakAssigned(zaakUuid: String) : LogEvent("Zaak ${'$'}zaakUuid assigned")
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports the description") {
                    findings shouldHaveSize 1
                }
            }
        }

        given("an event that builds its description with a function call") {
            val code = """
                import nl.info.zac.log.LogEvent

                fun describe(zaakUuid: String) = "Zaak " + zaakUuid
                class ZaakAssigned(zaakUuid: String) : LogEvent(describe(zaakUuid))
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports the description") {
                    findings shouldHaveSize 1
                }
            }
        }

        given("a sealed event that passes on the description of its subclasses") {
            val code = """
                import nl.info.zac.log.LogEvent

                sealed class ZaakEvent(description: String, val zaakUuid: String) : LogEvent(description) {
                    class ZaakAssigned(zaakUuid: String) : ZaakEvent("Zaak assigned", zaakUuid)
                }
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports nothing, because the subclass passes fixed text") {
                    findings.shouldBeEmpty()
                }
            }
        }

        given("a subclass of a sealed event that puts a value in its description") {
            val code = """
                import nl.info.zac.log.LogEvent

                sealed class ZaakEvent(description: String, val zaakUuid: String) : LogEvent(description) {
                    class ZaakAssigned(zaakUuid: String) : ZaakEvent("Zaak ${'$'}zaakUuid assigned", zaakUuid)
                }
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports the description of the subclass") {
                    findings shouldHaveSize 1
                }
            }
        }

        given("a concrete event that passes on a description it receives") {
            val code = """
                import nl.info.zac.log.LogEvent

                class AnyEvent(description: String) : LogEvent(description)
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports the description, because every caller could pass any text") {
                    findings shouldHaveSize 1
                }
            }
        }

        given("a class that is no log event and puts a value in the argument of its supertype") {
            val code = """
                open class Message(val text: String)
                class Greeting(name: String) : Message("Hello ${'$'}name")
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports nothing") {
                    findings.shouldBeEmpty()
                }
            }
        }
    }
})
