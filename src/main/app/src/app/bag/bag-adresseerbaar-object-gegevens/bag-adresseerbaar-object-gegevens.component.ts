/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";

@Component({
  selector: "zac-bag-adresseerbaar-object-gegevens",
  imports: [StaticTextComponent],
  standalone: true,
  templateUrl: "./bag-adresseerbaar-object-gegevens.component.html",
  styleUrl: "./bag-adresseerbaar-object-gegevens.component.less",
})
export class BagAdresseerbaarObjectGegevensComponent {
  readonly adresseerbaarObject =
    input.required<GeneratedType<"RestAdresseerbaarObject">>();
}
