/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { BpmnModdle, ModdleElement } from "bpmn-moddle";
import flowable from "./flowable.json";
import { moddleObjectsIn } from "./moddle";
import {
  conditionOf,
  hasSequenceFlowPanel,
  isDefaultFlow,
  routeOf,
} from "./sequence-flow";

function childrenOf(element: ModdleElement, property: string) {
  return moddleObjectsIn(element.get(property));
}

async function sequenceFlows() {
  const { rootElement } = await new BpmnModdle({ flowable }).fromXML(
    `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" id="Definitions_sequence_flow" targetNamespace="http://www.flowable.org/processdef">
  <process id="beoordelen" isExecutable="true">
    <startEvent id="Start" />
    <serviceTask id="Controleren" name="Controleren aanvraag" default="Doorgaan" />
    <userTask id="Beoordelen" name="Beoordelen aanvraag" />
    <exclusiveGateway id="Besluit" default="Geweigerd" />
    <inclusiveGateway id="Adviseurs" default="GeenAdvies" />
    <parallelGateway id="Splitsing" />
    <endEvent id="Einde" name="Verleend" />
    <sequenceFlow id="NaarControleren" sourceRef="Start" targetRef="Controleren" />
    <sequenceFlow id="Doorgaan" sourceRef="Controleren" targetRef="Beoordelen" />
    <sequenceFlow id="Afbreken" sourceRef="Controleren" targetRef="Einde">
      <conditionExpression xsi:type="tFormalExpression"><![CDATA[\${afbreken}]]></conditionExpression>
    </sequenceFlow>
    <sequenceFlow id="NaarBesluit" sourceRef="Beoordelen" targetRef="Besluit" />
    <sequenceFlow id="Geweigerd" sourceRef="Besluit" targetRef="Einde" />
    <sequenceFlow id="Verleend" sourceRef="Besluit" targetRef="Einde">
      <conditionExpression xsi:type="tFormalExpression"><![CDATA[\${beoordeling == 'verleend'}]]></conditionExpression>
    </sequenceFlow>
    <sequenceFlow id="GeenAdvies" sourceRef="Adviseurs" targetRef="Einde" />
    <sequenceFlow id="JuridischAdvies" sourceRef="Adviseurs" targetRef="Einde">
      <conditionExpression xsi:type="tFormalExpression"><![CDATA[\${juridischAdvies}]]></conditionExpression>
    </sequenceFlow>
    <sequenceFlow id="ParallelleTak" sourceRef="Splitsing" targetRef="Einde" />
  </process>
</definitions>`,
  );
  const [process] = childrenOf(rootElement, "rootElements");
  return Object.fromEntries(
    childrenOf(process, "flowElements")
      .filter((element) => element.$type === "bpmn:SequenceFlow")
      .map((element) => [String(element.get("id")), element]),
  );
}

describe("the sequence flow panel", () => {
  it("should be shown for a flow out of an exclusive gateway or a task, and not for a flow out of an event", async () => {
    const { NaarControleren, Afbreken, NaarBesluit, Geweigerd, Verleend } =
      await sequenceFlows();

    expect(hasSequenceFlowPanel(NaarControleren)).toBe(false);
    expect(hasSequenceFlowPanel(Afbreken)).toBe(true);
    expect(hasSequenceFlowPanel(NaarBesluit)).toBe(true);
    expect(hasSequenceFlowPanel(Geweigerd)).toBe(true);
    expect(hasSequenceFlowPanel(Verleend)).toBe(true);
  });

  it("should be shown for a branch of an inclusive gateway, and not for a branch of a parallel gateway, which has no conditions", async () => {
    const { GeenAdvies, JuridischAdvies, ParallelleTak } =
      await sequenceFlows();

    expect(hasSequenceFlowPanel(GeenAdvies)).toBe(true);
    expect(hasSequenceFlowPanel(JuridischAdvies)).toBe(true);
    expect(hasSequenceFlowPanel(ParallelleTak)).toBe(false);
  });

  it("should read the condition expression and the default flow of a branch of an inclusive gateway", async () => {
    const { GeenAdvies, JuridischAdvies } = await sequenceFlows();

    expect(conditionOf(JuridischAdvies)).toBe("${juridischAdvies}");
    expect(isDefaultFlow(GeenAdvies)).toBe(true);
    expect(isDefaultFlow(JuridischAdvies)).toBe(false);
  });

  it("should read the condition expression of a gateway branch and of a flow out of a task, and an empty text for a flow without one", async () => {
    const { Afbreken, Doorgaan, Geweigerd, Verleend } = await sequenceFlows();

    expect(conditionOf(Verleend)).toBe("${beoordeling == 'verleend'}");
    expect(conditionOf(Afbreken)).toBe("${afbreken}");
    expect(conditionOf(Geweigerd)).toBe("");
    expect(conditionOf(Doorgaan)).toBe("");
  });

  it("should name the route of a branch by the names of its ends, and by the id of an end without a name", async () => {
    const { NaarBesluit, Verleend } = await sequenceFlows();

    expect(routeOf(NaarBesluit)).toBe("Beoordelen aanvraag → Besluit");
    expect(routeOf(Verleend)).toBe("Besluit → Verleend");
  });

  it("should mark only the flow that its gateway or task names as its default", async () => {
    const { Geweigerd, Verleend, Doorgaan, Afbreken } = await sequenceFlows();

    expect(isDefaultFlow(Geweigerd)).toBe(true);
    expect(isDefaultFlow(Verleend)).toBe(false);
    expect(isDefaultFlow(Doorgaan)).toBe(true);
    expect(isDefaultFlow(Afbreken)).toBe(false);
  });
});
