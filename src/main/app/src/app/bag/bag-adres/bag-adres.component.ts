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
import { BagAdresseerbaarObjectGegevensComponent } from "../bag-adresseerbaar-object-gegevens/bag-adresseerbaar-object-gegevens.component";
import { BagNummeraanduidingGegevensComponent } from "../bag-nummeraanduiding-gegevens/bag-nummeraanduiding-gegevens.component";
import { BagOpenbareRuimteGegevensComponent } from "../bag-openbare-ruimte-gegevens/bag-openbare-ruimte-gegevens.component";
import { BagWoonplaatsGegevensComponent } from "../bag-woonplaats-gegevens/bag-woonplaats-gegevens.component";

@Component({
  selector: "zac-bag-adres",
  imports: [
    I18nKeyPipe,
    MatCardModule,
    TranslatePipe,
    StaticTextComponent,
    BagAdresseerbaarObjectGegevensComponent,
    BagNummeraanduidingGegevensComponent,
    BagOpenbareRuimteGegevensComponent,
    BagWoonplaatsGegevensComponent,
  ],
  standalone: true,
  templateUrl: "./bag-adres.component.html",
  styleUrl: "./bag-adres.component.less",
})
export class BagAdresComponent {
  readonly adres = input.required<GeneratedType<"RestBagAdres">>();
  readonly adresRegels = input<string>();
}
