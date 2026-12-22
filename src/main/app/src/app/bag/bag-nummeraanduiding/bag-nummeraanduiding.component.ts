/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { MatCardModule } from "@angular/material/card";
import { TranslatePipe } from "@ngx-translate/core";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { BagOpenbareRuimteGegevensComponent } from "../bag-openbare-ruimte-gegevens/bag-openbare-ruimte-gegevens.component";
import { BagWoonplaatsGegevensComponent } from "../bag-woonplaats-gegevens/bag-woonplaats-gegevens.component";

@Component({
  selector: "zac-bag-nummeraanduiding",
  templateUrl: "./bag-nummeraanduiding.component.html",
  styleUrl: "./bag-nummeraanduiding.component.less",
  standalone: true,
  imports: [
    I18nKeyPipe,
    MatCardModule,
    TranslatePipe,
    StaticTextComponent,
    BagOpenbareRuimteGegevensComponent,
    BagWoonplaatsGegevensComponent,
  ],
})
export class BagNummeraanduidingComponent {
  readonly nummeraanduiding =
    input.required<GeneratedType<"RestNummeraanduiding">>();
}
