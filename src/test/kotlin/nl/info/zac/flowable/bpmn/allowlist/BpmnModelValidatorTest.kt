/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.bpmn.allowlist

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotBeEmpty
import java.io.File

class BpmnModelValidatorTest : BehaviorSpec({
    fun bpmnContent(processContent: String) =
        """<?xml version="1.0" encoding="UTF-8"?>
        <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                     xmlns:flowable="http://flowable.org/bpmn"
                     targetNamespace="https://example.com/bpmn">
          <process id="fakeProcess" name="fakeProcessName" isExecutable="true">
            $processContent
          </process>
        </definitions>"""

    given("the BPMN models of ZAC's own tests, test data and end-to-end tests") {
        val bpmnFiles = listOf("src/itest/resources/bpmn", "scripts/test-data/bpmn", "src/e2e")
            .map(::File)
            .flatMap { directory -> directory.walk().filter { it.isFile && it.extension == "bpmn" }.toList() }

        then("they contain no violations, so that the models that ZAC supports can still be uploaded") {
            bpmnFiles.shouldNotBeEmpty()
            bpmnFiles.forEach { BpmnModelValidator.findViolations(it.readText()).shouldBeEmpty() }
        }
    }

    given("a model with a user task, all three kinds of gateway, a ZAC delegate and a terminate end event") {
        val processDefinitionContent = bpmnContent(
            """
            <startEvent id="start"/>
            <sequenceFlow id="flow1" sourceRef="start" targetRef="gateway"/>
            <exclusiveGateway id="gateway"/>
            <sequenceFlow id="flow2" sourceRef="gateway" targetRef="parallel">
              <conditionExpression><![CDATA[${'$'}{testProcess == 'assignZaak'}]]></conditionExpression>
            </sequenceFlow>
            <parallelGateway id="parallel"/>
            <sequenceFlow id="flow3" sourceRef="parallel" targetRef="inclusive"/>
            <inclusiveGateway id="inclusive"/>
            <sequenceFlow id="flow3b" sourceRef="inclusive" targetRef="userTask">
              <conditionExpression><![CDATA[${'$'}{selectedBehandelaars.a}]]></conditionExpression>
            </sequenceFlow>
            <userTask id="userTask" name="Task" flowable:assignee="${'$'}{var:get(zaakBehandelaar)}"
                      flowable:candidateGroups="${'$'}{zaakGroep}">
              <extensionElements>
                <flowable:executionListener event="start" expression="${'$'}{execution.setVariable('a', zaakGroep)}"/>
              </extensionElements>
            </userTask>
            <sequenceFlow id="flow4" sourceRef="userTask" targetRef="serviceTask"/>
            <serviceTask id="serviceTask" flowable:class="net.atos.zac.flowable.delegate.SuspendZaakDelegate">
              <extensionElements>
                <flowable:field name="aantalDagen"><flowable:expression><![CDATA[${'$'}{suspendDays}]]></flowable:expression></flowable:field>
                <flowable:field name="reden"><flowable:string><![CDATA[${'$'}{not evaluated}]]></flowable:string></flowable:field>
              </extensionElements>
            </serviceTask>
            <sequenceFlow id="flow5" sourceRef="serviceTask" targetRef="end"/>
            <endEvent id="end"><terminateEventDefinition/></endEvent>
            """
        )

        then("no violations are found") {
            BpmnModelValidator.findViolations(processDefinitionContent).shouldBeEmpty()
        }
    }

    given("a model with a text annotation from Flowable Design with text that is not a valid expression") {
        val processDefinitionContent = bpmnContent(
            """
            <textAnnotation id="annotation" xmlns:design="http://flowable.org/design">
              <extensionElements>
                <design:text><![CDATA[Zaken ${'$'}{var:get(zaakBehandelaar} and ${'$'}{''.getClass()}]]></design:text>
              </extensionElements>
              <text>Zaken ${'$'}{var:get(zaakBehandelaar} and ${'$'}{''.getClass()}</text>
            </textAnnotation>
            """
        )

        then(
            "no violations are found, because Flowable never evaluates the text of a text annotation " +
                "or the copy of that text that Flowable Design keeps in its extension elements"
        ) {
            BpmnModelValidator.findViolations(processDefinitionContent).shouldBeEmpty()
        }
    }

    given("models with an element or attribute that ZAC does not support") {
        then("each is reported as a violation of its element") {
            listOf(
                Pair(
                    """<serviceTask id="shell" flowable:type="shell"/>""",
                    "'shell': service task of type 'shell' is not allowed"
                ),
                Pair(
                    """<serviceTask id="http" flowable:type="http"/>""",
                    "'http': service task of type 'http' is not allowed"
                ),
                Pair(
                    """<serviceTask id="mail" flowable:type="mail"/>""",
                    "'mail': service task of type 'mail' is not allowed"
                ),
                Pair(
                    """<scriptTask id="script" scriptFormat="groovy"><script>println 'x'</script></scriptTask>""",
                    "'script': element ScriptTask is not allowed"
                ),
                Pair(
                    """<serviceTask id="other" flowable:class="java.lang.ProcessBuilder"/>""",
                    "'other': service task class 'java.lang.ProcessBuilder' is not a ZAC delegate"
                ),
                Pair(
                    """<serviceTask id="delegate" flowable:delegateExpression="${'$'}{someBean}"/>""",
                    "'delegate': service task with implementation type 'delegateExpression' is not allowed"
                ),
                Pair(
                    """<serviceTask id="expression" flowable:expression="${'$'}{zaakGroep}"/>""",
                    "'expression': service task with implementation type 'expression' is not allowed"
                ),
                Pair(
                    """<startEvent id="timer"><timerEventDefinition>
                      <timeDuration>PT1M</timeDuration>
                    </timerEventDefinition></startEvent>""",
                    "'timer': start event with TimerEventDefinition is not allowed"
                ),
                Pair(
                    """<startEvent id="message"><messageEventDefinition messageRef="m"/></startEvent>""",
                    "'message': start event with MessageEventDefinition is not allowed"
                ),
                Pair(
                    """<startEvent id="signal"><signalEventDefinition signalRef="s"/></startEvent>""",
                    "'signal': start event with SignalEventDefinition is not allowed"
                ),
                Pair(
                    """<userTask id="listener"><extensionElements>
                      <flowable:taskListener event="create" class="com.example.Listener"/>
                    </extensionElements></userTask>""",
                    "'listener': listener class 'com.example.Listener' is not a ZAC delegate"
                ),
                Pair(
                    """<userTask id="listener"><extensionElements>
                      <flowable:executionListener event="start" delegateExpression="${'$'}{someBean}"/>
                    </extensionElements></userTask>""",
                    "'listener': listener with implementation type 'delegateExpression' is not allowed"
                ),
                Pair(
                    """<userTask id="name" name="${'$'}{''.getClass()}"/>""",
                    "'name': method call 'getClass' is not allowed"
                )
            ).forEach { (processContent, violation) ->
                BpmnModelValidator.findViolations(bpmnContent(processContent)) shouldContainExactly listOf(violation)
            }
        }
    }

    given("a model with a multi-instance user task with a collection handler class and a variable aggregation class") {
        val processDefinitionContent = bpmnContent(
            """
            <userTask id="multiInstance">
              <multiInstanceLoopCharacteristics isSequential="false">
                <extensionElements>
                  <flowable:collection class="com.example.CollectionHandler">
                    <flowable:expression>${'$'}{zaakGroep}</flowable:expression>
                  </flowable:collection>
                  <flowable:variableAggregation target="results" class="com.example.Aggregator"/>
                </extensionElements>
              </multiInstanceLoopCharacteristics>
            </userTask>
            """
        )

        then("both classes are violations, because Flowable would create them") {
            BpmnModelValidator.findViolations(processDefinitionContent) shouldContainExactly listOf(
                "'multiInstance': multi-instance collection handler 'com.example.CollectionHandler' is not allowed",
                "'multiInstance': multi-instance variable aggregation 'com.example.Aggregator' is not allowed"
            )
        }
    }

    given("a model with a sequence flow condition that has a language") {
        val processDefinitionContent = bpmnContent(
            """
            <sequenceFlow id="flow" sourceRef="gateway" targetRef="end">
              <conditionExpression language="juel">${'$'}{zaakGroep == 'a'}</conditionExpression>
            </sequenceFlow>
            """
        )

        then("the language is a violation, because Flowable would run the condition as a script") {
            BpmnModelValidator.findViolations(processDefinitionContent) shouldContainExactly listOf(
                "'flow': condition with language 'juel' is not allowed"
            )
        }
    }

    given("a model with an expression that a comment or a processing instruction splits in two") {
        then("the joined expression is checked, because Flowable joins the text of an element") {
            listOf("<!-- comment -->", "<?instruction?>").forEach { separator ->
                val processDefinitionContent = bpmnContent(
                    """
                    <sequenceFlow id="flow" sourceRef="gateway" targetRef="end">
                      <conditionExpression>${'$'}$separator{''.getClass()}</conditionExpression>
                    </sequenceFlow>
                    """
                )

                BpmnModelValidator.findViolations(processDefinitionContent) shouldContainExactly listOf(
                    "'flow': method call 'getClass' is not allowed"
                )
            }
        }
    }

    given("a model with a process-level event listener") {
        val processDefinitionContent = bpmnContent(
            """<extensionElements><flowable:eventListener class="com.example.Listener"/></extensionElements>"""
        )

        then("the event listener is a violation of the process") {
            BpmnModelValidator.findViolations(processDefinitionContent) shouldContainExactly listOf(
                "'fakeProcess': event listener 'com.example.Listener' is not allowed"
            )
        }
    }
})
