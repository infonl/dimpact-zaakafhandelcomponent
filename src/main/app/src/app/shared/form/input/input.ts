/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { booleanAttribute, Component, computed, input } from "@angular/core";
import { AbstractControl, ReactiveFormsModule } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import { MatInputModule } from "@angular/material/input";
import { TranslatePipe } from "@ngx-translate/core";
import { CapitalizeFirstLetterPipe } from "../../pipes/capitalizeFirstLetter.pipe";
import { SingleInputFormField } from "../BaseFormField";
import { FormHelper } from "../helpers";

@Component({
  selector: "zac-input",
  imports: [
    ReactiveFormsModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    TranslatePipe,
    CapitalizeFirstLetterPipe,
  ],
  standalone: true,
  templateUrl: "./input.html",
})
export class ZacInput<
  Form extends Record<string, AbstractControl>,
  Key extends keyof Form,
  Option extends Form[Key]["value"],
  DisplayValue extends keyof Option | ((option: Option) => string),
> extends SingleInputFormField<Form, Key, Option> {
  public override readonly readonly = input(false, {
    transform: booleanAttribute,
  });
  /**
   * Use `digits` for an identifier, such as a BSN: it accepts digits only, but its value stays
   * text, so that leading zeros are kept.
   */
  public readonly type = input<"text" | "number" | "digits">("text");

  /**
   * When a `displayValue` is declared, the `input` will be hidden, and it will use an overlay for the value.
   * The input will also be put in a `readonly` mode.
   */
  public readonly displayValue = input<DisplayValue>();

  protected readonly maxlength = computed(() =>
    FormHelper.getValidatorValue("maxLength", this.control() ?? null),
  );
  protected readonly min = computed(() =>
    FormHelper.getValidatorValue("min", this.control() ?? null),
  );
  protected readonly max = computed(() =>
    FormHelper.getValidatorValue("max", this.control() ?? null),
  );

  protected readonly isNumber = computed(() => {
    const type = this.type();
    if (type !== "text") return type === "number";
    return Number.isFinite(this.min()) || Number.isFinite(this.max());
  });

  protected readonly valueLength = computed(() => {
    const value: unknown = this.value();
    if (typeof value === "number") return String(value).length;
    return typeof value === "string" ? value.length : 0;
  });

  constructor() {
    super();
    this.rejectBlankWhenRequired();
  }

  protected getDisplayValue = (option?: Option | null) => {
    if (!option) return null;

    const displayValue = this.displayValue();
    switch (typeof displayValue) {
      case "undefined":
        return String(option);
      case "function":
        return displayValue.call(this, option);
      default:
        return String(option[displayValue as unknown as keyof Option]);
    }
  };
}
