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

function isFlowableField(value: ModdleObject) {
  return value.$type === "flowable:Field";
}

export function extensionElementsOf(businessObject: ModdleObject) {
  return businessObject.get("extensionElements") as
    | ExtensionElements
    | undefined;
}

export function delegateFieldsOf(
  businessObject: ModdleObject,
): DelegateField[] {
  return (extensionElementsOf(businessObject)?.values ?? [])
    .filter(isFlowableField)
    .map((field) => {
      const expression = field.get("expression");
      return {
        name: textOf(field.get("name")),
        kind: expression === undefined ? "string" : "expression",
        value: textOf(expression ?? field.get("string")),
      };
    });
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
