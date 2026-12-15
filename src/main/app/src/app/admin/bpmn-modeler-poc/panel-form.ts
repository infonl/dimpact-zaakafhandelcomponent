/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";

export type FieldKind = "string" | "expression";

export const FIELD_KINDS: FieldKind[] = ["string", "expression"];

export interface DelegateField {
  name: string;
  kind: FieldKind;
  value: string;
}

export type FieldForm = {
  name: FormControl<string>;
  kind: FormControl<FieldKind>;
  value: FormControl<string>;
};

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
