/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, input } from "@angular/core";
import { MatExpansionModule } from "@angular/material/expansion";
import { ZacTextarea } from "../../../../shared/form/textarea/textarea";
import { ActiesForm } from "./acties-form";

@Component({
  selector: "zac-parameters-step-acties",
  imports: [MatExpansionModule, ZacTextarea],
  standalone: true,
  templateUrl: "./parameters-step-acties.component.html",
})
export class ParametersStepActiesComponent {
  readonly form = input.required<ActiesForm>();

  protected readonly acties = computed(() =>
    this.form().controls.map((actieForm) => ({
      form: actieForm,
      naam: actieForm.controls.naam.value,
    })),
  );
}
