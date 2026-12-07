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
import io.kotest.matchers.string.shouldContain

class NonStandardLogFieldNameTest : BehaviorSpec({
    val environment = createEnvironment()
    val rule = NonStandardLogFieldName(Config.empty)

    fun lint(code: String) = rule.lintWithContext(environment, code, LOG_EVENT_STUB, LOG_FIELD_NAMES_STUB)

    context("The field names of a log event") {
        given("an event whose fields use the standard field names") {
            val code = """
                import nl.info.zac.log.LogEvent

                class ZaakAssigned(val zaakUuid: String, val groupId: String) : LogEvent("Zaak assigned")
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports nothing") {
                    findings.shouldBeEmpty()
                }
            }
        }

        given("an event with a field that spells a standard field name differently") {
            val code = """
                import nl.info.zac.log.LogEvent

                class ZaakAssigned(val zaakidentificatie: String) : LogEvent("Zaak assigned")
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports the field and names the standard field name") {
                    findings shouldHaveSize 1
                    findings.single().message shouldContain "'zaakIdentificatie'"
                }
            }
        }

        given("an event with a field that names a ZAC concept with a key that is no standard field name") {
            val code = """
                import nl.info.zac.log.LogEvent

                class ZaakAssigned(val zaakNr: String) : LogEvent("Zaak assigned")
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports the field") {
                    findings shouldHaveSize 1
                    findings.single().message shouldContain "'zaakNr'"
                }
            }
        }

        given("an event with such a field in its body") {
            val code = """
                import nl.info.zac.log.LogEvent

                class ZaakAssigned(zaakNummer: String) : LogEvent("Zaak assigned") {
                    val zaakID = zaakNummer
                }
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports the field, because the log record also holds the fields of the body") {
                    findings shouldHaveSize 1
                    findings.single().message shouldContain "'zaakID'"
                }
            }
        }

        given("an event with a field that is no shared concept") {
            val code = """
                import nl.info.zac.log.LogEvent

                class TemplateMissing(val templateName: String) : LogEvent("Template missing")
            """.trimIndent()

            `when`("the rule checks it") {
                val findings = lint(code)

                then("it reports nothing") {
                    findings.shouldBeEmpty()
                }
            }
        }

        given("a class that is no log event with a field that names a ZAC concept with a key") {
            val code = """
                class Zaak(val zaakNr: String)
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
