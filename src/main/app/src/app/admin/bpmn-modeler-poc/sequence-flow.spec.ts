/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { BpmnModdle, ModdleElement } from "bpmn-moddle";
import flowable from "./flowable.json";
import {
  conditionOf,
  isDefaultFlow,
  isGatewayBranch,
  routeOf,
} from "./sequence-flow";

function isModdleElement(value: unknown): value is ModdleElement {
  return typeof value === "object" && value !== null && "$type" in value;
}

function childrenOf(element: ModdleElement, property: string) {
  const children = element.get(property);
  return Array.isArray(children) ? children.filter(isModdleElement) : [];
}

async function sequenceFlows() {
  const { rootElement } = await new BpmnModdle({ flowable }).fromXML(
    `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" id="Definitions_sequence_flow" targetNamespace="http://www.flowable.org/processdef">
  <process id="beoordelen" isExecutable="true">
    <userTask id="Beoordelen" name="Beoordelen aanvraag" />
    <exclusiveGateway id="Besluit" default="Geweigerd" />
    <endEvent id="Einde" name="Verleend" />
    <sequenceFlow id="NaarBesluit" sourceRef="Beoordelen" targetRef="Besluit" />
    <sequenceFlow id="Geweigerd" sourceRef="Besluit" targetRef="Einde" />
    <sequenceFlow id="Verleend" sourceRef="Besluit" targetRef="Einde">
      <conditionExpression xsi:type="tFormalExpression"><![CDATA[\${beoordeling == 'verleend'}]]></conditionExpression>
    </sequenceFlow>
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
  it("should be shown only for a branch of an exclusive gateway", async () => {
    const { NaarBesluit, Geweigerd, Verleend } = await sequenceFlows();

    expect(isGatewayBranch(NaarBesluit)).toBe(false);
    expect(isGatewayBranch(Geweigerd)).toBe(true);
    expect(isGatewayBranch(Verleend)).toBe(true);
  });

  it("should read the condition expression, and an empty text for a branch without one", async () => {
    const { Geweigerd, Verleend } = await sequenceFlows();

    expect(conditionOf(Verleend)).toBe("${beoordeling == 'verleend'}");
    expect(conditionOf(Geweigerd)).toBe("");
  });

  it("should name the route of a branch by the names of its ends, and by the id of an end without a name", async () => {
    const { NaarBesluit, Verleend } = await sequenceFlows();

    expect(routeOf(NaarBesluit)).toBe("Beoordelen aanvraag → Besluit");
    expect(routeOf(Verleend)).toBe("Besluit → Verleend");
  });

  it("should mark only the branch that the gateway names as its default", async () => {
    const { Geweigerd, Verleend } = await sequenceFlows();

    expect(isDefaultFlow(Geweigerd)).toBe(true);
    expect(isDefaultFlow(Verleend)).toBe(false);
  });
});
