/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { Component, input } from "@angular/core";
import { AbstractControl, ReactiveFormsModule } from "@angular/forms";
import { MatError, MatHint, MatLabel } from "@angular/material/form-field";
import {
  MatSlideToggle,
  MatSlideToggleModule,
} from "@angular/material/slide-toggle";
import { TranslatePipe } from "@ngx-translate/core";
import { CapitalizeFirstLetterPipe } from "../../pipes/capitalizeFirstLetter.pipe";
import { SingleInputFormField } from "../BaseFormField";

@Component({
  selector: "zac-toggle",
  imports: [
    ReactiveFormsModule,
    MatSlideToggleModule,
    MatError,
    MatHint,
    MatLabel,
    TranslatePipe,
    CapitalizeFirstLetterPipe,
  ],
  standalone: true,
  templateUrl: "./toggle.html",
  styleUrl: "./toggle.less",
})
export class ZacToggle<
  Form extends Record<string, AbstractControl>,
  Key extends keyof Form,
  Option extends Form[Key]["value"],
> extends SingleInputFormField<Form, Key, Option> {
  readonly labelPosition = input<MatSlideToggle["labelPosition"]>("after");
}
