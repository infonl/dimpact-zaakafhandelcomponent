/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { _IdGenerator } from "@angular/cdk/a11y";
import { Component, inject } from "@angular/core";
import { AbstractControl, ReactiveFormsModule } from "@angular/forms";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatRadioModule } from "@angular/material/radio";
import { TranslatePipe } from "@ngx-translate/core";
import { CapitalizeFirstLetterPipe } from "../../pipes/capitalizeFirstLetter.pipe";
import { MultiInputFormField } from "../BaseFormField";

@Component({
  selector: "zac-radio",
  imports: [
    ReactiveFormsModule,
    MatRadioModule,
    MatFormFieldModule,
    TranslatePipe,
    CapitalizeFirstLetterPipe,
  ],
  standalone: true,
  templateUrl: "./radio.html",
})
export class ZacRadio<
  Form extends Record<string, AbstractControl>,
  Key extends keyof Form,
  Option extends Form[Key]["value"],
  OptionDisplayValue extends keyof Option | ((option: Option) => string),
> extends MultiInputFormField<Form, Key, Option, OptionDisplayValue> {
  protected readonly labelId = inject(_IdGenerator).getId("zac-radio-label-");
}
