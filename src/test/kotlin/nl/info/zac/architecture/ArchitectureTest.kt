/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.architecture

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaField
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields
import com.tngtech.archunit.library.freeze.FreezingArchRule.freeze
import io.kotest.core.spec.style.BehaviorSpec
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar
import java.util.TimeZone

private const val REST_LAYER_PACKAGE = "nl.info.zac.app.."
private const val CLIENT_PACKAGE = "nl.info.client.."
private const val GENERATED_PACKAGE = "..generated.."
private const val TIME_PACKAGE = "nl.info.zac.time.."

class ArchitectureTest : BehaviorSpec({
    val zacClasses = ClassFileImporter()
        .withImportOption(ImportOption.DoNotIncludeTests())
        .importPackages("nl.info", "net.atos")

    context("The dependencies of the domain code") {
        given("the domain classes outside the REST layer") {
            `when`("their dependencies are checked") {
                then("they do not depend on the REST layer, apart from the frozen existing violations") {
                    freeze(
                        noClasses()
                            .that().resideInAnyPackage("nl.info.zac..", "net.atos..")
                            .and().resideOutsideOfPackage(REST_LAYER_PACKAGE)
                            .should().dependOnClassesThat().resideInAPackage(REST_LAYER_PACKAGE)
                    ).check(zacClasses)
                }
            }
        }
    }

    context("The dependencies of the clients of external APIs") {
        given("the client classes") {
            `when`("their dependencies are checked") {
                then("they do not depend on the REST layer") {
                    noClasses()
                        .that().resideInAPackage(CLIENT_PACKAGE)
                        .should().dependOnClassesThat().resideInAPackage(REST_LAYER_PACKAGE)
                        .check(zacClasses)
                }
            }
        }
    }

    context("The enums of the REST API") {
        given("the fields of the classes in the REST layer") {
            `when`("the enums in their types are checked") {
                then(
                    "none is an enum of a generated API client, because such an enum writes the value of the " +
                        "external API and not the name of the constant"
                ) {
                    noFields()
                        .that().areDeclaredInClassesThat().resideInAPackage(REST_LAYER_PACKAGE)
                        .should(haveAnEnumInTheirType("of a generated API client") { it.isOfAGeneratedApiClient() })
                        .check(zacClasses)
                }

                then("none has a JSON-B serializer or adapter, so that JSON-B writes the name of the constant") {
                    noFields()
                        .that().areDeclaredInClassesThat().resideInAPackage(REST_LAYER_PACKAGE)
                        .should(
                            haveAnEnumInTheirType("with a JSON-B serializer or adapter") { enum ->
                                !enum.isOfAGeneratedApiClient() && JSONB_TYPE_ANNOTATIONS.any(enum::isAnnotatedWith)
                            }
                        )
                        .check(zacClasses)
                }

                then("none has a constant with a name that is not in upper case") {
                    noFields()
                        .that().areDeclaredInClassesThat().resideInAPackage(REST_LAYER_PACKAGE)
                        .should(
                            haveAnEnumInTheirType("with a constant that is not in upper case") { enum ->
                                enum.enumConstants.any { !UPPER_CASE_CONSTANT.matches(it.name()) }
                            }
                        )
                        .check(zacClasses)
                }
            }
        }
    }

    context("The coding conventions") {
        given("all ZAC classes") {
            `when`("their fields are checked") {
                then("no field is annotated with @Inject, because ZAC uses constructor injection") {
                    noFields().should().beAnnotatedWith("jakarta.inject.Inject").check(zacClasses)
                }
            }
        }

        given("the ZAC classes that are not generated") {
            `when`("their dependencies are checked") {
                then("they do not depend on the javax Java EE APIs that Jakarta EE replaced") {
                    noClasses()
                        .that().resideOutsideOfPackage(GENERATED_PACKAGE)
                        .should().dependOnClassesThat().resideInAnyPackage(
                            "javax.annotation",
                            "javax.annotation.security..",
                            "javax.annotation.sql..",
                            "javax.ejb..",
                            "javax.enterprise..",
                            "javax.inject..",
                            "javax.jms..",
                            "javax.json..",
                            "javax.mail..",
                            "javax.persistence..",
                            "javax.security.enterprise..",
                            "javax.servlet..",
                            "javax.transaction",
                            "javax.validation..",
                            "javax.websocket..",
                            "javax.ws.rs.."
                        )
                        .check(zacClasses)
                }
            }
        }
    }

    context("The handling of dates and times") {
        given("the ZAC classes outside the time package that are not generated") {
            `when`("their method calls are checked") {
                then(
                    "they do not read the system time zone or the system clock, do not convert a date to a " +
                        "point in time with a time zone of their own, and do not use the date classes that " +
                        "compute in the system time zone"
                ) {
                    noClasses()
                        .that().resideOutsideOfPackages(TIME_PACKAGE, GENERATED_PACKAGE)
                        .should().callMethod(ZoneId::class.java, "systemDefault")
                        .orShould().callMethod(TimeZone::class.java, "getDefault")
                        .orShould().callMethod(Clock::class.java, "systemDefaultZone")
                        .orShould().callMethod(LocalDate::class.java, "now")
                        .orShould().callMethod(LocalDate::class.java, "now", ZoneId::class.java)
                        .orShould().callMethod(LocalDateTime::class.java, "now")
                        .orShould().callMethod(LocalDateTime::class.java, "now", ZoneId::class.java)
                        .orShould().callMethod(ZonedDateTime::class.java, "now")
                        .orShould().callMethod(ZonedDateTime::class.java, "now", ZoneId::class.java)
                        .orShould().callMethod(OffsetDateTime::class.java, "now")
                        .orShould().callMethod(OffsetDateTime::class.java, "now", ZoneId::class.java)
                        .orShould().callMethod(LocalDate::class.java, "atStartOfDay", ZoneId::class.java)
                        .orShould().dependOnClassesThat().areAssignableTo(Calendar::class.java)
                        .orShould().dependOnClassesThat().resideInAPackage("org.apache.commons.lang3.time..")
                        .check(zacClasses)
                }
            }
        }
    }

    context("The logging") {
        given("the ZAC classes outside the log package") {
            `when`("their dependencies are checked") {
                then("they log only through ZacLogger, not through another logging API") {
                    LoggingArchitectureRules.noOtherLoggingApi.check(zacClasses)
                }

                then("they do not print to the console or print a stack trace") {
                    LoggingArchitectureRules.noConsoleOutput.check(zacClasses)
                }
            }
        }
    }
})

private val UPPER_CASE_CONSTANT = Regex("[A-Z][A-Z0-9]*(_[A-Z0-9]+)*")
private val JSONB_TYPE_ANNOTATIONS = listOf(
    "jakarta.json.bind.annotation.JsonbTypeSerializer",
    "jakarta.json.bind.annotation.JsonbTypeDeserializer",
    "jakarta.json.bind.annotation.JsonbTypeAdapter"
)

private fun JavaClass.isOfAGeneratedApiClient() =
    packageName.startsWith("nl.info.client.") && ".generated" in packageName

private fun haveAnEnumInTheirType(description: String, isForbidden: (JavaClass) -> Boolean) =
    object : ArchCondition<JavaField>("have an enum $description in their type") {
        override fun check(field: JavaField, events: ConditionEvents) {
            field.type.allInvolvedRawTypes
                .filter { it.isEnum && isForbidden(it) }
                .forEach { enum ->
                    events.add(SimpleConditionEvent.satisfied(field, "${field.description} has the type ${enum.name}"))
                }
        }
    }
