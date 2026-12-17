/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import type { ModdleElement } from "bpmn-moddle";
import type { DelegateField } from "./panel-form";

export type ModdleObject = ModdleElement;

export interface ExtensionElements extends ModdleObject {
  values?: ModdleObject[];
}

// bpmn-moddle keeps these Flowable Design edge attributes, but reports every one of them as unknown
const IGNORED_IMPORT_WARNING =
  /^unknown attribute <flowable:((source|target)Docker[XY]|rotation)>/;

// bpmn-js types import warnings as strings, but reports them as objects with a message
function warningMessage(warning: unknown) {
  return typeof warning === "object" && warning !== null && "message" in warning
    ? String(warning.message)
    : String(warning);
}

export function relevantImportWarnings(warnings: unknown[]) {
  return warnings
    .map(warningMessage)
    .filter((message) => !IGNORED_IMPORT_WARNING.test(message));
}

export function textOf(value: unknown) {
  return typeof value === "string" ? value : "";
}

export function isModdleObject(value: unknown): value is ModdleObject {
  return typeof value === "object" && value !== null && "$type" in value;
}

export function moddleObjectsIn(value: unknown) {
  return Array.isArray(value) ? value.filter(isModdleObject) : [];
}

const CHILD_PROPERTIES = ["participants", "flowElements", "artifacts"];

function childrenOf(element: ModdleObject) {
  const owner =
    element.$type === "bpmn:Participant" ? element.get("processRef") : element;
  return isModdleObject(owner)
    ? CHILD_PROPERTIES.flatMap((property) =>
        moddleObjectsIn(owner.get(property)),
      )
    : [];
}

function withDescendants(element: ModdleObject): ModdleObject[] {
  return [element, ...childrenOf(element).flatMap(withDescendants)];
}

/**
 * Every element of the model, also those without a shape, which bpmn-js leaves out of the diagram but the upload
 * checks. A participant stands for its process, so a process of a participant is not listed apart.
 */
export function modelElementsOf(definitions: ModdleObject) {
  const rootElements = moddleObjectsIn(definitions.get("rootElements"));
  const processesOfParticipants = new Set(
    rootElements
      .flatMap((rootElement) =>
        moddleObjectsIn(rootElement.get("participants")),
      )
      .map((participant) => participant.get("processRef")),
  );
  return rootElements
    .filter((rootElement) => !processesOfParticipants.has(rootElement))
    .flatMap(withDescendants);
}

function isFlowableField(value: ModdleObject) {
  return value.$type === "flowable:Field";
}

export function extensionElementsOf(businessObject: ModdleObject) {
  return businessObject.get("extensionElements") as
    | ExtensionElements
    | undefined;
}

export function delegateFieldOf(field: ModdleObject): DelegateField {
  const expression = field.get("expression");
  return {
    name: textOf(field.get("name")),
    kind: expression === undefined ? "string" : "expression",
    value: textOf(expression ?? field.get("string")),
  };
}

export function delegateFieldsOf(
  businessObject: ModdleObject,
): DelegateField[] {
  return (extensionElementsOf(businessObject)?.values ?? [])
    .filter(isFlowableField)
    .map(delegateFieldOf);
}

export function replaceFields(
  values: ModdleObject[],
  fields: ModdleObject[],
): ModdleObject[] {
  const firstFieldIndex = values.findIndex(isFlowableField);
  const otherValues = values.filter((value) => !isFlowableField(value));
  const fieldsIndex = firstFieldIndex === -1 ? 0 : firstFieldIndex;
  return [
    ...otherValues.slice(0, fieldsIndex),
    ...fields,
    ...otherValues.slice(fieldsIndex),
  ];
}
