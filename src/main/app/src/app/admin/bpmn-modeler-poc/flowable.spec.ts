/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { BpmnModdle } from "bpmn-moddle";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import flowable from "./flowable.json";

const FLOWABLE_NAMESPACE = "http://flowable.org/bpmn";
const DESIGN_NAMESPACE = "http://flowable.org/design";

const FLOWABLE_DESIGN_EXPORT_FILE = join(
  __dirname,
  "bpmn-modeler-test/itProcessDefinition.flowable-design.bpmn",
);

// saved by this modeler; the integration tests run zaken through it
const ITEST_MODEL_FILE = join(
  __dirname,
  "../../../../../../itest/resources/bpmn/itProcessDefinition.bpmn",
);

const MODEL_WITH_LISTENERS = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:flowable="${FLOWABLE_NAMESPACE}" id="Definitions_listeners" targetNamespace="http://www.flowable.org/processdef">
  <process id="listeners" isExecutable="true">
    <extensionElements>
      <flowable:executionListener event="start" expression="\${zaakVariabelenService.toString()}" />
    </extensionElements>
    <startEvent id="Start" />
    <userTask id="Behandelen" flowable:candidateGroups="behandelaars">
      <extensionElements>
        <flowable:taskListener event="create" expression="\${task.setPriority(50)}" />
        <flowable:taskListener event="complete" class="net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate">
          <flowable:field name="resultaattypeOmschrijving">
            <flowable:string>Afgehandeld</flowable:string>
          </flowable:field>
        </flowable:taskListener>
      </extensionElements>
    </userTask>
    <sequenceFlow id="Flow_1" sourceRef="Start" targetRef="Behandelen">
      <extensionElements>
        <flowable:executionListener event="take" class="net.atos.zac.flowable.delegate.SuspendZaakDelegate">
          <flowable:field name="aantalDagen">
            <flowable:expression>\${dagen}</flowable:expression>
          </flowable:field>
        </flowable:executionListener>
      </extensionElements>
    </sequenceFlow>
  </process>
</definitions>`;

function elementsOf(xml: string) {
  const document = new DOMParser().parseFromString(xml, "application/xml");
  return Array.from(document.getElementsByTagName("*"));
}

function ownerId(element: Element) {
  return element.closest("[id]")?.getAttribute("id") ?? "definitions";
}

function attributesOf(element: Element, namespace: string | null) {
  return Array.from(element.attributes)
    .filter((attribute) => attribute.namespaceURI === namespace)
    .map((attribute) => `@${attribute.localName}=${attribute.value}`)
    .sort();
}

function ownTextOf(element: Element) {
  return Array.from(element.childNodes)
    .filter((node) => node.nodeType !== node.ELEMENT_NODE)
    .map((node) => node.textContent ?? "")
    .join("")
    .trim();
}

function flowableData(xml: string) {
  return elementsOf(xml).flatMap((element) => [
    ...attributesOf(element, FLOWABLE_NAMESPACE).map(
      (attribute) => `${ownerId(element)} ${attribute}`,
    ),
    ...(element.namespaceURI === FLOWABLE_NAMESPACE
      ? [
          `${ownerId(element)} <${element.localName} ${attributesOf(element, null).join(" ")}>${ownTextOf(element)}`,
        ]
      : []),
  ]);
}

function designData(xml: string) {
  return elementsOf(xml).flatMap((element) => [
    ...Array.from(element.attributes)
      .filter((attribute) => attribute.namespaceURI === DESIGN_NAMESPACE)
      .map(
        (attribute) =>
          `${ownerId(element)} @${attribute.localName}=${attribute.value}`,
      ),
    ...(element.namespaceURI === DESIGN_NAMESPACE
      ? [`${ownerId(element)} <${element.localName}>${element.textContent}`]
      : []),
  ]);
}

describe("the Flowable moddle descriptor", () => {
  const flowableDesignExport = readFileSync(
    FLOWABLE_DESIGN_EXPORT_FILE,
    "utf-8",
  );
  let exported = "";

  beforeAll(async () => {
    const moddle = new BpmnModdle({ flowable });
    const { rootElement } = await moddle.fromXML(flowableDesignExport);
    exported = (await moddle.toXML(rootElement, { format: true })).xml;
  });

  it("should keep every flowable: attribute and element when a ZAC model is opened and saved again", () => {
    expect(flowableData(flowableDesignExport)).not.toHaveLength(0);
    expect(flowableData(exported)).toEqual(flowableData(flowableDesignExport));
  });

  it("should keep every design: attribute and element when a ZAC model is opened and saved again", () => {
    expect(designData(flowableDesignExport)).not.toHaveLength(0);
    expect(designData(exported)).toEqual(designData(flowableDesignExport));
  });

  it("should give the itest model saved by this modeler the same flowable: and design: data as the Flowable Design export, in any order, because the modeler writes the diagram edges in another order", () => {
    const itestModel = readFileSync(ITEST_MODEL_FILE, "utf-8");

    expect(flowableData(itestModel).sort()).toEqual(
      flowableData(flowableDesignExport).sort(),
    );
    expect(designData(itestModel)).toEqual(designData(flowableDesignExport));
  });
});

describe("the Flowable moddle descriptor with listeners", () => {
  it("should keep every task listener and execution listener with its fields when a model is opened and saved again", async () => {
    const moddle = new BpmnModdle({ flowable });
    const { rootElement } = await moddle.fromXML(MODEL_WITH_LISTENERS);
    const exported = (await moddle.toXML(rootElement, { format: true })).xml;

    expect(flowableData(MODEL_WITH_LISTENERS)).not.toHaveLength(0);
    expect(flowableData(exported)).toEqual(flowableData(MODEL_WITH_LISTENERS));
  });
});
