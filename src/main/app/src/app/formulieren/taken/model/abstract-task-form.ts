/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable } from "@angular/core";
import { FormBuilder, FormGroup } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { FormField } from "../../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../../shared/utils/generated-types";

@Injectable({
  providedIn: "root",
})
export abstract class AbstractTaskForm {
  protected readonly formBuilder = inject(FormBuilder);
  protected readonly translateService = inject(TranslateService);

  abstract requestForm(
    zaak: GeneratedType<"RestZaak">,
    planItem?: GeneratedType<"RestPlanItem">,
  ): Promise<FormField[]>;
  abstract handleForm(
    taak: GeneratedType<"RestTask">,
    zaak?: GeneratedType<"RestZaak">,
  ): Promise<FormField[]>;

  /**
   * Called once the task is completed. Forms whose fields depend on what completing did -
   * signing a document, for instance - should return the changed fields here. Returns the
   * same fields by default.
   */
  onTaskCompleted(
    _taak: GeneratedType<"RestTask">,
    _form: FormGroup,
    formFields: FormField[],
  ): Promise<FormField[]> | FormField[] {
    return formFields;
  }
}
