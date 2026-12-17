/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input, output } from "@angular/core";
import { MatIconModule } from "@angular/material/icon";
import { MatTabsModule } from "@angular/material/tabs";
import { TranslatePipe } from "@ngx-translate/core";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { KlantGegevens } from "../../../model/klanten/klant-gegevens";
import { BedrijfZoekComponent } from "../../../zoek/bedrijven/bedrijf-zoek.component";
import { PersoonZoekComponent } from "../../../zoek/personen/persoon-zoek.component";

@Component({
  selector: "zac-klant-koppel-initiator-persoon",
  imports: [
    MatIconModule,
    MatTabsModule,
    TranslatePipe,
    PersoonZoekComponent,
    BedrijfZoekComponent,
  ],
  templateUrl: "./klant-koppel-initiator.component.html",
})
export class KlantKoppelInitiator {
  readonly type = input<"persoon" | "bedrijf">("persoon");
  readonly zaaktypeUUID = input<string | null | undefined>(null);
  readonly klantGegevens = output<KlantGegevens>();

  klantGeselecteerd(klant: GeneratedType<"RestBedrijf" | "RestPersoon">): void {
    this.klantGegevens.emit(new KlantGegevens(klant));
  }
}
