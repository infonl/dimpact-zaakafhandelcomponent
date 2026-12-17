/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { BpmnModdle, ModdleElement } from "bpmn-moddle";
import flowable from "./flowable.json";
import { moddleObjectsIn } from "./moddle";
import {
  modelErrorsOf,
  problemsOf,
  sortByProblem,
  withoutLoopToggles,
  zacContextPadEntries,
  zacPaletteEntries,
  zacReplaceEntries,
  zacViolationsOf,
} from "./zac-restrictions";

const FLOWABLE_NAMESPACE = "http://flowable.org/bpmn";

function modelWith(processContent: string) {
  return `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:flowable="${FLOWABLE_NAMESPACE}" id="Definitions_restrictions" targetNamespace="http://www.flowable.org/processdef">
  <process id="restrictions" isExecutable="true">${processContent}</process>
</definitions>`;
}

function childrenOf(element: ModdleElement, property: string) {
  return moddleObjectsIn(element.get(property));
}

async function violationsPerElement(
  processContent: string,
  check: (element: ModdleElement) => string[] = zacViolationsOf,
) {
  const { rootElement } = await new BpmnModdle({ flowable }).fromXML(
    modelWith(processContent),
  );
  const [process] = childrenOf(rootElement, "rootElements");
  return Object.fromEntries(
    [process, ...childrenOf(process, "flowElements")].map((element) => [
      element.get("id"),
      check(element),
    ]),
  );
}

describe("zacViolationsOf", () => {
  it("should accept the elements that ZAC runs", async () => {
    const violations = await violationsPerElement(`
      <startEvent id="Start" />
      <userTask id="Behandelen" />
      <serviceTask id="Status" flowable:class="net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate" />
      <exclusiveGateway id="Keuze" />
      <inclusiveGateway id="Adviseurs" />
      <parallelGateway id="Splitsing" />
      <sequenceFlow id="Flow" sourceRef="Keuze" targetRef="Splitsing">
        <conditionExpression>\${akkoord}</conditionExpression>
      </sequenceFlow>
      <endEvent id="Einde" />
      <endEvent id="Afbreken"><terminateEventDefinition /></endEvent>
    `);

    expect(violations).toEqual({
      restrictions: [],
      Start: [],
      Behandelen: [],
      Status: [],
      Keuze: [],
      Adviseurs: [],
      Splitsing: [],
      Flow: [],
      Einde: [],
      Afbreken: [],
    });
  });

  it("should name every other element type, such as a manual task, a complex gateway and an intermediate event", async () => {
    const violations = await violationsPerElement(`
      <manualTask id="Signaleringsmail" />
      <complexGateway id="Adviseurs" />
      <intermediateThrowEvent id="Tussenstap" />
    `);

    expect(violations).toEqual({
      restrictions: [],
      Signaleringsmail: ["Manual task"],
      Adviseurs: ["Complex gateway"],
      Tussenstap: ["Intermediate throw event"],
    });
  });

  it("should ask for a type on a plain task, because ZAC runs only user tasks and service tasks", async () => {
    const violations = await violationsPerElement(`<task id="Taak" />`);

    expect(violations["Taak"]).toEqual(["Task zonder type"]);
  });

  it("should name the event definition of a start event and of an end event that is not a terminate end event", async () => {
    const violations = await violationsPerElement(`
      <startEvent id="Start"><timerEventDefinition /></startEvent>
      <endEvent id="Einde"><messageEventDefinition /></endEvent>
    `);

    expect(violations["Start"]).toEqual(["Timer start event"]);
    expect(violations["Einde"]).toEqual(["Message end event"]);
  });

  it("should reject a service task without a delegate class, and name what it uses instead", async () => {
    const violations = await violationsPerElement(`
      <serviceTask id="Expressie" flowable:delegateExpression="net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate" />
      <serviceTask id="Mail" flowable:type="mail" />
      <serviceTask id="Leeg" />
    `);

    expect(violations["Expressie"]).toEqual([
      "Service task met delegate expression",
    ]);
    expect(violations["Mail"]).toEqual(["Service task van type 'mail'"]);
    expect(violations["Leeg"]).toEqual(["Service task zonder delegate class"]);
  });

  it("should accept a service task with both a delegate class and a delegate expression, because Flowable runs the class", async () => {
    const violations = await violationsPerElement(`
      <serviceTask id="Status" flowable:class="net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate" flowable:delegateExpression="\${status}" />
    `);

    expect(violations["Status"]).toEqual([]);
  });

  it("should reject a condition with a language, because Flowable runs it as a script", async () => {
    const violations = await violationsPerElement(`
      <startEvent id="Start" />
      <endEvent id="Einde" />
      <sequenceFlow id="Flow" sourceRef="Start" targetRef="Einde">
        <conditionExpression language="groovy">akkoord == true</conditionExpression>
      </sequenceFlow>
    `);

    expect(violations["Flow"]).toEqual([
      "Sequence flow met conditietaal 'groovy'",
    ]);
  });

  it("should accept a branch of an exclusive gateway without a condition, because the upload accepts it", async () => {
    const violations = await violationsPerElement(`
      <exclusiveGateway id="Besluit" />
      <endEvent id="Einde" />
      <sequenceFlow id="Eerste" sourceRef="Besluit" targetRef="Einde" />
      <sequenceFlow id="Tweede" sourceRef="Besluit" targetRef="Einde" />
    `);

    expect(violations["Eerste"]).toEqual([]);
    expect(violations["Tweede"]).toEqual([]);
  });

  it("should accept a listener with a class or an expression, and reject an event listener and a listener with a delegate expression", async () => {
    const violations = await violationsPerElement(`
      <extensionElements>
        <flowable:eventListener events="TASK_CREATED" class="nl.example.Listener" />
        <flowable:executionListener event="start" expression="\${zaak.start()}" />
      </extensionElements>
      <userTask id="Behandelen">
        <extensionElements>
          <flowable:taskListener event="create" class="net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate" />
          <flowable:taskListener event="complete" delegateExpression="\${afronden}" />
        </extensionElements>
      </userTask>
    `);

    expect(violations).toEqual({
      restrictions: ["Event listener"],
      Behandelen: ["Task listener met delegate expression"],
    });
  });
});

describe("modelErrorsOf", () => {
  it("should reject a branch of an exclusive gateway without a condition that is not the default flow, because Flowable takes it as true", async () => {
    const violations = await violationsPerElement(
      `
      <exclusiveGateway id="Besluit" default="Geweigerd" />
      <endEvent id="Einde" />
      <sequenceFlow id="Geweigerd" sourceRef="Besluit" targetRef="Einde" />
      <sequenceFlow id="Verleend" sourceRef="Besluit" targetRef="Einde">
        <conditionExpression>\${beoordeling == 'verleend'}</conditionExpression>
      </sequenceFlow>
      <sequenceFlow id="ZonderConditie" sourceRef="Besluit" targetRef="Einde" />
      <sequenceFlow id="LegeConditie" sourceRef="Besluit" targetRef="Einde">
        <conditionExpression> </conditionExpression>
      </sequenceFlow>
    `,
      modelErrorsOf,
    );

    expect(violations["Geweigerd"]).toEqual([]);
    expect(violations["Verleend"]).toEqual([]);
    expect(violations["ZonderConditie"]).toEqual([
      "Tak van exclusive gateway zonder conditie",
    ]);
    expect(violations["LegeConditie"]).toEqual([
      "Tak van exclusive gateway zonder conditie",
    ]);
  });

  it("should accept a branch of an inclusive gateway without a condition, because Flowable then always takes that branch next to the others", async () => {
    const violations = await violationsPerElement(
      `
      <inclusiveGateway id="Adviseurs" />
      <endEvent id="Einde" />
      <sequenceFlow id="Altijd" sourceRef="Adviseurs" targetRef="Einde" />
      <sequenceFlow id="Juridisch" sourceRef="Adviseurs" targetRef="Einde">
        <conditionExpression>\${juridischAdvies}</conditionExpression>
      </sequenceFlow>
    `,
      modelErrorsOf,
    );

    expect(violations["Altijd"]).toEqual([]);
    expect(violations["Juridisch"]).toEqual([]);
  });

  it("should reject a branch of an inclusive gateway without a condition next to a default flow, because Flowable then never takes the default flow", async () => {
    const violations = await violationsPerElement(
      `
      <inclusiveGateway id="Adviseurs" default="GeenAdvies" />
      <endEvent id="Einde" />
      <sequenceFlow id="GeenAdvies" sourceRef="Adviseurs" targetRef="Einde" />
      <sequenceFlow id="Altijd" sourceRef="Adviseurs" targetRef="Einde" />
      <sequenceFlow id="Juridisch" sourceRef="Adviseurs" targetRef="Einde">
        <conditionExpression>\${juridischAdvies}</conditionExpression>
      </sequenceFlow>
    `,
      modelErrorsOf,
    );

    expect(violations["Altijd"]).toEqual([
      "Tak van inclusive gateway zonder conditie naast een default flow",
    ]);
    expect(violations["GeenAdvies"]).toEqual([]);
    expect(violations["Juridisch"]).toEqual([]);
  });

  it("should reject a multi-instance activity without a collection or a cardinality, and a standard loop, because Flowable does not run them", async () => {
    const violations = await violationsPerElement(
      `
      <userTask id="ZonderCollectie">
        <multiInstanceLoopCharacteristics isSequential="false" />
      </userTask>
      <userTask id="MetCollectie">
        <multiInstanceLoopCharacteristics isSequential="true" flowable:collection="\${adviseurs}" />
      </userTask>
      <userTask id="MetCardinaliteit">
        <multiInstanceLoopCharacteristics isSequential="false">
          <loopCardinality>3</loopCardinality>
        </multiInstanceLoopCharacteristics>
      </userTask>
      <userTask id="Loop">
        <standardLoopCharacteristics />
      </userTask>
    `,
      modelErrorsOf,
    );

    expect(violations["ZonderCollectie"]).toEqual([
      "Multi-instance zonder collection of cardinality",
    ]);
    expect(violations["MetCollectie"]).toEqual([]);
    expect(violations["MetCardinaliteit"]).toEqual([]);
    expect(violations["Loop"]).toEqual([
      "Loop: niet ondersteund door Flowable",
    ]);
  });

  it("should reject a field without a name or without a value, in a service task and in a listener, because Flowable injects a field by its name", async () => {
    const violations = await violationsPerElement(
      `
      <serviceTask id="Status" flowable:class="net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate">
        <extensionElements>
          <flowable:field name="">
            <flowable:string>Afgehandeld</flowable:string>
          </flowable:field>
          <flowable:field name="statustypeOmschrijving" />
          <flowable:field name="resultaattypeOmschrijving">
            <flowable:expression>\${resultaat}</flowable:expression>
          </flowable:field>
        </extensionElements>
      </serviceTask>
      <userTask id="Behandelen">
        <extensionElements>
          <flowable:taskListener event="complete" class="net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate">
            <flowable:field name="aantalDagen">
              <flowable:expression> </flowable:expression>
            </flowable:field>
          </flowable:taskListener>
        </extensionElements>
      </userTask>
    `,
      modelErrorsOf,
    );

    expect(violations["Status"]).toEqual([
      "Veld zonder naam",
      "Veld 'statustypeOmschrijving' zonder waarde",
    ]);
    expect(violations["Behandelen"]).toEqual([
      "Veld 'aantalDagen' zonder waarde",
    ]);
  });

  it("should accept the only branch of an exclusive gateway without a condition", async () => {
    const violations = await violationsPerElement(
      `
      <exclusiveGateway id="Besluit" />
      <endEvent id="Einde" />
      <sequenceFlow id="Enige" sourceRef="Besluit" targetRef="Einde" />
    `,
      modelErrorsOf,
    );

    expect(violations["Enige"]).toEqual([]);
  });

  it("should reject a conditional flow out of a task with an empty condition, as the replace menu creates it, and accept a plain flow out of a task", async () => {
    const violations = await violationsPerElement(
      `
      <serviceTask id="Controleren" />
      <endEvent id="Einde" />
      <sequenceFlow id="LegeConditie" sourceRef="Controleren" targetRef="Einde">
        <conditionExpression></conditionExpression>
      </sequenceFlow>
      <sequenceFlow id="SpatieConditie" sourceRef="Controleren" targetRef="Einde">
        <conditionExpression> </conditionExpression>
      </sequenceFlow>
      <sequenceFlow id="MetConditie" sourceRef="Controleren" targetRef="Einde">
        <conditionExpression>\${afbreken}</conditionExpression>
      </sequenceFlow>
      <sequenceFlow id="ZonderConditie" sourceRef="Controleren" targetRef="Einde" />
    `,
      modelErrorsOf,
    );

    expect(violations["LegeConditie"]).toEqual([
      "Conditional flow zonder conditie",
    ]);
    expect(violations["SpatieConditie"]).toEqual([
      "Conditional flow zonder conditie",
    ]);
    expect(violations["MetConditie"]).toEqual([]);
    expect(violations["ZonderConditie"]).toEqual([]);
  });
});

describe("problemsOf", () => {
  it("should say of an unsupported part that ZAC does not support it, and give an error in the model as it is", async () => {
    const problems = await violationsPerElement(
      `
      <scriptTask id="Bereken" />
      <exclusiveGateway id="Besluit" />
      <endEvent id="Einde" />
      <sequenceFlow id="Eerste" sourceRef="Besluit" targetRef="Einde" />
      <sequenceFlow id="Tweede" sourceRef="Besluit" targetRef="Einde" />
    `,
      problemsOf,
    );

    expect(problems["Bereken"]).toEqual([
      "Script task: niet ondersteund door ZAC",
    ]);
    expect(problems["Eerste"]).toEqual([
      "Tak van exclusive gateway zonder conditie",
    ]);
  });
});

describe("the menus of the modeler", () => {
  it("should offer in the replace menu only the elements that ZAC runs", () => {
    const entries = zacReplaceEntries({
      "replace-with-user-task": "user task",
      "replace-with-service-task": "service task",
      "replace-with-parallel-gateway": "parallel gateway",
      "replace-with-manual-task": "manual task",
      "replace-with-script-task": "script task",
      "replace-with-inclusive-gateway": "inclusive gateway",
      "replace-with-complex-gateway": "complex gateway",
      "replace-with-timer-start": "timer start event",
    });

    expect(Object.keys(entries)).toEqual([
      "replace-with-user-task",
      "replace-with-service-task",
      "replace-with-parallel-gateway",
      "replace-with-inclusive-gateway",
    ]);
  });

  it("should offer a sequence, default and conditional flow, because the properties card edits the flows out of a task as well", () => {
    const entries = zacReplaceEntries({
      "replace-with-sequence-flow": "sequence flow",
      "replace-with-default-flow": "default flow",
      "replace-with-conditional-flow": "conditional flow",
    });

    expect(Object.keys(entries)).toEqual([
      "replace-with-sequence-flow",
      "replace-with-default-flow",
      "replace-with-conditional-flow",
    ]);
  });

  it("should leave out the loop toggles in the header of the replace menu, because Flowable does not run a standard loop and the panel cannot give a multi-instance activity its collection", () => {
    const headerEntries = withoutLoopToggles({
      "toggle-loop": "loop",
      "toggle-parallel-mi": "parallel multi-instance",
      "toggle-sequential-mi": "sequential multi-instance",
      "toggle-non-interrupting": "non-interrupting",
    });

    expect(Object.keys(headerEntries)).toEqual(["toggle-non-interrupting"]);
  });

  it("should keep the tools of the palette and remove the elements that ZAC does not run", () => {
    const entries = zacPaletteEntries({
      "hand-tool": "hand tool",
      "create.start-event": "start event",
      "create.task": "task",
      "create.intermediate-event": "intermediate event",
      "create.subprocess-expanded": "sub-process",
      "create.data-object": "data object",
      "create.participant-expanded": "pool",
      "create.group": "group",
    });

    expect(Object.keys(entries)).toEqual([
      "hand-tool",
      "create.start-event",
      "create.task",
    ]);
  });

  it("should keep the actions of the context pad and remove the append entries of the elements that ZAC does not run", () => {
    const entries = zacContextPadEntries({
      "append.end-event": "end event",
      "append.gateway": "gateway",
      "append.append-task": "task",
      "append.intermediate-event": "intermediate event",
      "append.receive-task": "receive task",
      "append.timer-intermediate-event": "timer event",
      replace: "replace",
      delete: "delete",
      connect: "connect",
    });

    expect(Object.keys(entries)).toEqual([
      "append.end-event",
      "append.gateway",
      "append.append-task",
      "replace",
      "delete",
      "connect",
    ]);
  });
});

describe("sortByProblem", () => {
  it("should put the same problems together, alphabetically, and keep the order of the model within a problem", () => {
    const rows = sortByProblem([
      { id: "script1", name: "Bereken", problem: "Script task" },
      { id: "group1", name: "group1", problem: "Group" },
      { id: "script2", name: "Controleer", problem: "Script task" },
    ]);

    expect(rows.map(({ id }) => id)).toEqual(["group1", "script1", "script2"]);
  });
});
