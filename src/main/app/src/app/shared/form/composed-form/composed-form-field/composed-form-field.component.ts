/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { booleanAttribute, Component, input } from "@angular/core";
import { FormGroup } from "@angular/forms";
import { MatLabel } from "@angular/material/form-field";
import { MatIcon } from "@angular/material/icon";
import { TranslatePipe } from "@ngx-translate/core";
import { ZacAutoComplete } from "../../auto-complete/auto-complete";
import { ZacCheckbox } from "../../checkbox/checkbox";
import { ZacDate } from "../../date/date";
import { ZacDocuments } from "../../documents/documents";
import { ZacHtmlEditor } from "../../html-editor/html-editor";
import { ZacInput } from "../../input/input";
import { ZacRadio } from "../../radio/radio";
import { ZacSelect } from "../../select/select";
import { ZacTextarea } from "../../textarea/textarea";
import { Form, FormField } from "../form-field.types";

@Component({
  selector: "zac-composed-form-field",
  templateUrl: "./composed-form-field.component.html",
  styleUrl: "./composed-form-field.component.less",
  imports: [
    MatIcon,
    MatLabel,
    TranslatePipe,
    ZacAutoComplete,
    ZacCheckbox,
    ZacDate,
    ZacDocuments,
    ZacHtmlEditor,
    ZacInput,
    ZacRadio,
    ZacSelect,
    ZacTextarea,
  ],
})
export class ZacComposedFormField<F extends Form> {
  readonly form = input.required<FormGroup<F>>();
  readonly field = input.required<FormField>();
  readonly formValue = input<ReturnType<FormGroup<F>["getRawValue"]>>();
  readonly readonly = input(false, { transform: booleanAttribute });
}
