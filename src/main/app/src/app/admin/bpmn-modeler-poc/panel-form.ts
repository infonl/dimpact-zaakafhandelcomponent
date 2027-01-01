/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { ModdleObject, textOf } from "./moddle";

export const FIELD_KINDS = ["string", "expression"] as const;

export type FieldKind = (typeof FIELD_KINDS)[number];

export const FIELD_KIND_LABELS: Record<FieldKind, string> = {
  string: "String",
  expression: "Expression",
};

export type DelegateField = {
  name: string;
  kind: FieldKind;
  value: string;
};

export type FieldForm = {
  name: FormControl<string>;
  kind: FormControl<FieldKind>;
  value: FormControl<string>;
};

type AttributeMap<Key extends string = string> = readonly (readonly [
  Key,
  string,
])[];

export const SERVICE_TASK_ATTRIBUTES = [
  ["delegateClass", "flowable:class"],
] as const;

export const USER_TASK_ATTRIBUTES = [
  ["assignee", "flowable:assignee"],
  ["candidateGroups", "flowable:candidateGroups"],
  ["formKey", "flowable:formKey"],
  ["dueDate", "flowable:dueDate"],
] as const;

export type AttributeForm<Map extends AttributeMap> = Record<
  Map[number][0],
  FormControl<string>
>;

export function attributeValues(
  attributes: AttributeMap,
  businessObject: ModdleObject,
) {
  return Object.fromEntries(
    attributes.map(([key, attribute]) => [
      key,
      textOf(businessObject.get(attribute)),
    ]),
  );
}

export function attributeProperties<Key extends string>(
  attributes: AttributeMap<Key>,
  values: Record<Key, string>,
) {
  return Object.fromEntries(
    attributes.map(([key, attribute]) => [attribute, values[key] || undefined]),
  );
}

// written back on blur, so that one edit is one undo step
export function textControl() {
  return new FormControl("", { nonNullable: true, updateOn: "blur" });
}

// default values stay empty, because the clear button of zac-input resets to them
export function createFieldForm(field: DelegateField) {
  const form = new FormGroup<FieldForm>({
    name: textControl(),
    kind: new FormControl<FieldKind>("string", {
      nonNullable: true,
      validators: Validators.required,
    }),
    value: textControl(),
  });
  form.setValue(field);
  return form;
}

// a cleared zac-input holds null, where the model holds an empty string
function fieldKey({ name, kind, value }: DelegateField) {
  return JSON.stringify([textOf(name), kind, textOf(value)]);
}

export function sameFields(left: DelegateField[], right: DelegateField[]) {
  const rightKeys = right.map(fieldKey);
  return (
    left.length === right.length &&
    left.every((field, index) => fieldKey(field) === rightKeys[index])
  );
}
