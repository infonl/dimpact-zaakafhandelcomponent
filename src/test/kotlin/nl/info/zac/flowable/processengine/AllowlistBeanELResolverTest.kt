/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.processengine

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.flowable.common.engine.api.FlowableException
import org.flowable.common.engine.impl.el.DefaultExpressionManager
import org.flowable.common.engine.impl.variable.MapDelegateVariableContainer
import java.math.BigDecimal
import java.util.UUID

class AllowlistBeanELResolverTest : BehaviorSpec({
    val expressionManager = DefaultExpressionManager(null).apply { beanResolver = AllowlistBeanELResolver() }
    val execution = MapDelegateVariableContainer()
    val variables = MapDelegateVariableContainer(
        mapOf(
            "execution" to execution,
            "zaakGroep" to "groep",
            "zaakUuid" to UUID.randomUUID(),
            "email" to " Jan@ACME.com ",
            "amount" to BigDecimal("1000.005"),
            "count" to 42L,
            "names" to mutableListOf("a")
        ),
        execution
    )

    fun evaluate(expression: String): Any? = expressionManager.createExpression(expression).getValue(variables)

    given("expressions that reach a class, also through a process variable or a property name computed at run time") {
        listOf(
            "\${''.getClass().forName('java.lang.Runtime')}" to "method call 'getClass' is not allowed",
            "\${zaakGroep.class}" to "property 'class' is not allowed",
            "\${zaakUuid['cla'.concat('ss')]}" to "property 'class' is not allowed",
            "\${zaakGroep[zaakGroep.substring(0, 0).concat('class')]}" to "property 'class' is not allowed"
        ).forEach { (expression, violation) ->
            `when`("$expression is evaluated") {
                val flowableException = shouldThrow<FlowableException> { evaluate(expression) }

                then("it fails, so that the expression cannot run code that ZAC does not provide") {
                    generateSequence<Throwable>(flowableException) { it.cause }
                        .any { it.message.orEmpty().contains(violation) } shouldBe true
                }
            }
        }
    }

    given("an expression that reads a property of a Java object") {
        `when`("it is evaluated") {
            val flowableException = shouldThrow<FlowableException> { evaluate("\${zaakUuid.mostSignificantBits}") }

            then("it fails, because only the members of execution and task are allowed") {
                generateSequence<Throwable>(flowableException) { it.cause }
                    .any { it.message.orEmpty().contains("of a Java object is not allowed") } shouldBe true
            }
        }
    }

    given("expressions that use process variables and the variable methods of execution") {
        `when`("they are evaluated") {
            evaluate("\${execution.setVariable('copy', zaakGroep)}")

            then("they work as before") {
                execution.getVariable("copy") shouldBe "groep"
                evaluate("\${zaakGroep == 'groep' ? execution.getVariable('copy') : 'other'}") shouldBe "groep"
            }
        }
    }

    given("expressions that call a method of a string or a number") {
        `when`("they are evaluated") {
            then("they return the result of the method") {
                evaluate("\${email.trim().toLowerCase().endsWith('@acme.com')}") shouldBe true
                evaluate("\${zaakGroep.substring(0, 3) == 'gro'}") shouldBe true
                evaluate("\${zaakGroep.split('o')[0].concat('!').toUpperCase()}") shouldBe "GR!"
                evaluate("\${zaakGroep.replaceAll('[oe]', '').matches('[a-z]+')}") shouldBe true
                evaluate("\${amount.setScale(2, 4).multiply(2).add(1)}") shouldBe BigDecimal("2001.02")
                evaluate("\${count.intValue() * 1.2 > 50 ? 'high' : 'low'}") shouldBe "high"
            }
        }
    }

    given("expressions that call a method of a string or a number on an object of another type") {
        listOf(
            "\${names.add('b')}" to "method call 'add' is not allowed",
            "\${zaakUuid.toString()}" to "method call 'toString' is not allowed",
            "\${zaakGroep.setScale(2, 4)}" to "method call 'setScale' is not allowed",
            "\${count.add(1)}" to "method call 'add' is not allowed"
        ).forEach { (expression, violation) ->
            `when`("$expression is evaluated") {
                val flowableException = shouldThrow<FlowableException> { evaluate(expression) }

                then("it fails, because the process engine allows these methods only on a string or a number") {
                    generateSequence<Throwable>(flowableException) { it.cause }
                        .any { it.message.orEmpty().contains(violation) } shouldBe true
                }
            }
        }
    }

    given("a property name computed at run time that is not allowed") {
        `when`("it is evaluated on execution") {
            val flowableException = shouldThrow<FlowableException> { evaluate("\${execution['class']}") }

            then("it fails") {
                flowableException.cause?.message.orEmpty() shouldContain "property 'class' is not allowed"
            }
        }
    }
})
