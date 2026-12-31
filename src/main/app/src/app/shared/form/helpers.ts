/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import {
  AbstractControl,
  FormControl,
  ValidationErrors,
  Validators,
} from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { formatForDisplay, isPickedDate } from "../../date-time";
import { toI18nKey } from "../utils/i18n-key";

function toDisplayParameters(
  parameters: unknown,
  locale: string,
): Record<string, unknown> | undefined {
  if (!parameters || typeof parameters !== "object") return undefined;
  return Object.fromEntries(
    Object.entries(parameters).map(([name, value]) => [
      name,
      isPickedDate(value)
        ? formatForDisplay(value, "shortDate", locale)
        : value,
    ]),
  );
}

type ValidatorLimits = {
  maxlength?: { requiredLength: number };
  minLength?: { requiredLength: number };
  min?: { min: number };
  max?: { max: number };
};

export class FormHelper {
  static getErrorMessage(
    errors: ValidationErrors | null,
    translateService: TranslateService,
    locale: string,
  ): string | null {
    const [firstError] = Object.entries<unknown>(errors ?? {});
    if (!firstError) return null;

    const [error, parameters] = firstError;

    if (error === "custom") {
      const { message, ...rest } = parameters as ReturnType<
        typeof FormHelper.CustomErrorMessage
      >["custom"];
      return translateService.instant(message, rest);
    }

    return translateService.instant(
      toI18nKey(`validators.${error}`),
      toDisplayParameters(parameters, locale),
    );
  }

  static getValidatorValue(
    key: keyof typeof Validators,
    control?: AbstractControl | null,
  ) {
    if (!control?.validator) return null;
    const { validator } = control;
    const errorsFor = (value: unknown) =>
      validator(new FormControl(value)) as ValidatorLimits | null;

    switch (key) {
      case Validators.maxLength.name:
        return (
          errorsFor({ length: Infinity })?.maxlength?.requiredLength ?? null
        );
      case Validators.minLength.name:
        return (
          errorsFor({ length: -Infinity })?.minLength?.requiredLength ?? null
        );
      case Validators.min.name:
        return errorsFor(-Infinity)?.min?.min ?? null;
      case Validators.max.name:
        return errorsFor(Infinity)?.max?.max ?? null;
      default:
        return null;
    }
  }

  static CustomErrorMessage(key: string, params?: Record<string, unknown>) {
    return {
      custom: {
        message: key,
        ...params,
      },
    };
  }
}
