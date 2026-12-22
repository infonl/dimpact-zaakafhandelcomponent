/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input, output } from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatStepperModule } from "@angular/material/stepper";
import { TranslatePipe } from "@ngx-translate/core";

@Component({
  selector: "zac-parameters-step-buttons",
  imports: [MatButtonModule, MatStepperModule, TranslatePipe],
  standalone: true,
  templateUrl: "./parameters-step-buttons.component.html",
  styleUrl: "./parameters-step-buttons.component.less",
})
export class ParametersStepButtonsComponent {
  readonly isFirst = input(false);
  readonly isLast = input(false);
  readonly canSave = input.required<boolean>();
  readonly save = output();
}
