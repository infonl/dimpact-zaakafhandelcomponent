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

const MODEL_FILE = join(
  __dirname,
  "../../../../../../itest/resources/bpmn/itProcessDefinition.bpmn",
);

function elementsOf(xml: string) {
  const document = new DOMParser().parseFromString(xml, "application/xml");
  return Array.from(document.getElementsByTagName("*"));
}

function ownerId(element: Element) {
  return element.closest("[id]")?.getAttribute("id") ?? "definitions";
}

function delegateClasses(xml: string) {
  return elementsOf(xml)
    .map((element) => element.getAttributeNS(FLOWABLE_NAMESPACE, "class"))
    .filter((delegateClass) => delegateClass !== null);
}

function delegateFields(xml: string) {
  return elementsOf(xml)
    .filter(
      (element) =>
        element.namespaceURI === FLOWABLE_NAMESPACE &&
        element.localName === "field",
    )
    .map((field) => {
      const value = field.firstElementChild;
      return `${ownerId(field)} ${field.getAttribute("name")} ${value?.localName}=${value?.textContent}`;
    });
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
  const original = readFileSync(MODEL_FILE, "utf-8");
  let exported = "";

  beforeAll(async () => {
    const moddle = new BpmnModdle({ flowable });
    const { rootElement } = await moddle.fromXML(original);
    exported = (await moddle.toXML(rootElement, { format: true })).xml;
  });

  it("should keep every flowable:class when a ZAC model is opened and saved again", () => {
    expect(delegateClasses(original)).not.toHaveLength(0);
    expect(delegateClasses(exported)).toEqual(delegateClasses(original));
  });

  it("should keep every flowable:field with its value when a ZAC model is opened and saved again", () => {
    expect(delegateFields(original)).not.toHaveLength(0);
    expect(delegateFields(exported)).toEqual(delegateFields(original));
  });

  it("should keep every design: attribute and element when a ZAC model is opened and saved again", () => {
    expect(designData(original)).not.toHaveLength(0);
    expect(designData(exported)).toEqual(designData(original));
  });
});
