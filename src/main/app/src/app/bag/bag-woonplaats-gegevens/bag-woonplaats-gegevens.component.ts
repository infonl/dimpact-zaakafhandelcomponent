/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { TranslatePipe } from "@ngx-translate/core";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";

@Component({
  selector: "zac-bag-woonplaats-gegevens",
  templateUrl: "./bag-woonplaats-gegevens.component.html",
  styleUrl: "./bag-woonplaats-gegevens.component.less",
  standalone: true,
  imports: [I18nKeyPipe, StaticTextComponent, TranslatePipe],
})
export class BagWoonplaatsGegevensComponent {
  readonly woonplaats = input.required<GeneratedType<"RestWoonplaats">>();
}
