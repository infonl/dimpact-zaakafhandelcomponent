/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormGroup } from "@angular/forms";

/**
 * Fills a form with data the server sent again, such as after a screen event, without
 * overwriting what the user typed: a control the user changed keeps its value, every other
 * control gets the new one. Nested groups are filled the same way.
 */
export function fillPristineControls<Group extends FormGroup>(
  form: Group,
  value: Parameters<Group["patchValue"]>[0] | null,
) {
  for (const [name, controlValue] of Object.entries(value ?? {})) {
    const control = form.get(name);
    if (control instanceof FormGroup) {
      fillPristineControls(
        control,
        controlValue as Record<string, unknown> | null,
      );
      continue;
    }
    if (!control || control.dirty) continue;
    control.setValue(controlValue);
  }
}
