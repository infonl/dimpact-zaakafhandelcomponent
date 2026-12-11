/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.bpmn.allowlist

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize

class BpmnExpressionValidatorTest : BehaviorSpec({
    given("expressions that only use process variables, functions and the variable methods of execution and task") {
        then("no violations are found") {
            listOf(
                "\${zaakGroep}",
                "\${var:get(zaakBehandelaar)}",
                "\${taken:groep('userTaskId')}",
                "\${testProcess == 'assignZaak'}",
                "\${copyTaskUsesZaakDefaults ? var:get(zaakBehandelaar) : taken:behandelaar('hardCoded')}",
                "\${execution.setVariable('actualGroup', copyTaskUsesZaakDefaults ? zaakGroep : taken:groep('x'))}",
                "\${execution.processInstanceBusinessKey}",
                "\${task.assignee}",
                "\${zaak.omschrijving}",
                "\${zaak['omschrijving']}",
                "prefix \${zaakIdentificatie} suffix"
            ).forEach { expression ->
                BpmnExpressionValidator.findViolations(expression).shouldBeEmpty()
            }
        }
    }

    given("an expression that calls getClass and forName to reach the runtime") {
        val expression = "\${''.getClass().forName('java.lang.Runtime').getRuntime().exec('id')}"

        `when`("violations are searched for") {
            val violations = BpmnExpressionValidator.findViolations(expression)

            then("every method call is a violation, so that no class can be reached") {
                violations shouldContainExactly listOf(
                    "method call 'exec' is not allowed",
                    "method call 'getRuntime' is not allowed",
                    "method call 'forName' is not allowed",
                    "method call 'getClass' is not allowed"
                )
            }
        }
    }

    given("expressions that use the operators of the expression language") {
        then("no violations are found") {
            listOf(
                "\${amount * 1.2 > 1000 ? 'high' : 'low'}",
                "\${amount div 2 + amount mod 3 - 1 >= 4}",
                "\${a eq b and not (c ne d) or e lt f && g gt h || i le j}",
                "\${empty zaakGroep ? 'none' : zaakGroep}"
            ).forEach { expression ->
                BpmnExpressionValidator.findViolations(expression).shouldBeEmpty()
            }
        }
    }

    given("expressions that call a method of a string or a number on a process variable") {
        then("no violations are found, because the process engine checks the type of the process variable") {
            listOf(
                "\${email.toLowerCase().endsWith('@acme.com')}",
                "\${code.substring(0, 3) == 'ABC'}",
                "\${name.trim().strip().isBlank() || name.isEmpty() || name.length() > 10}",
                "\${name.contains('x') && name.startsWith('x') && name.indexOf('x') == name.lastIndexOf('x')}",
                "\${name.equals('x') || name.equalsIgnoreCase('x') || name.compareTo('x') == 0}",
                "\${name.charAt(0)}\${name.replace('a', 'b').replaceAll('[0-9]', '').concat('x').toUpperCase()}",
                "\${name.split(',')[0].matches('[a-z]+')}",
                "\${amount.intValue() + amount.longValue() + amount.doubleValue()}\${amount.toString()}",
                "\${amount.setScale(2, 4).add(1).multiply(2).compareTo(other) > 0}"
            ).forEach { expression ->
                BpmnExpressionValidator.findViolations(expression).shouldBeEmpty()
            }
        }
    }

    given("expressions that reach a class through a property") {
        then("the property is a violation") {
            listOf(
                "\${zaak.class}" to "property 'class' is not allowed",
                "\${zaak['class']}" to "property 'class' is not allowed",
                "\${execution.class}" to "property 'class' is not allowed",
                "\${execution.engineServices}" to "property 'engineServices' of execution or task is not allowed"
            ).forEach { (expression, violation) ->
                BpmnExpressionValidator.findViolations(expression) shouldContainExactly listOf(violation)
            }
        }
    }

    given("expressions that call a method that is not a variable method of execution or task, a string or a number") {
        then("the method call is a violation") {
            listOf(
                "\${zaakGroep.getBytes()}" to "method call 'getBytes' is not allowed",
                "\${zaakGroep.toUpperCase().intern()}" to "method call 'intern' is not allowed",
                "\${execution.getEngineServices()}" to "method call 'getEngineServices' of execution or task is not allowed",
                "\${someBean.doSomething(zaakGroep)}" to "method call 'doSomething' is not allowed"
            ).forEach { (expression, violation) ->
                BpmnExpressionValidator.findViolations(expression) shouldContainExactly listOf(violation)
            }
        }
    }

    given("an expression with a method call in the argument of an allowed method call") {
        val expression = "\${execution.setVariable('a', ''.getClass())}"

        then("the method call in the argument is a violation") {
            BpmnExpressionValidator.findViolations(expression) shouldContainExactly listOf(
                "method call 'getClass' is not allowed"
            )
        }
    }

    given("an expression with a lambda") {
        val expression = "\${(value -> value)('a')}"

        then("the lambda is a violation") {
            BpmnExpressionValidator.findViolations(expression) shouldContainExactly listOf(
                "lambda expressions are not allowed"
            )
        }
    }

    given("an expression that cannot be parsed") {
        then("it is a violation, because Flowable cannot evaluate it either") {
            BpmnExpressionValidator.findViolations("\${zaakGroep") shouldHaveSize 1
        }
    }
})
