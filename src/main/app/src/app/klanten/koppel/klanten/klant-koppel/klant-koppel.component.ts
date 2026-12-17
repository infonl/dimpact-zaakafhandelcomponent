/*
 * SPDX-FileCopyrightText: 2024-2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input, output } from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatDividerModule } from "@angular/material/divider";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer } from "@angular/material/sidenav";
import { MatTabsModule } from "@angular/material/tabs";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe } from "@ngx-translate/core";
import { KlantGegevens } from "../../../model/klanten/klant-gegevens";
import { KlantKoppelBetrokkeneComponent } from "../klant-koppel-betrokkene/klant-koppel-betrokkene.component";
import { KlantKoppelInitiator } from "../klant-koppel-initiator/klant-koppel-initiator.component";

@Component({
  selector: "zac-klant-koppel",
  standalone: true,
  imports: [
    MatButtonModule,
    MatDividerModule,
    MatExpansionModule,
    MatIconModule,
    MatTabsModule,
    MatToolbarModule,
    KlantKoppelBetrokkeneComponent,
    KlantKoppelInitiator,
    TranslatePipe,
  ],
  templateUrl: "./klant-koppel.component.html",
})
export class KlantKoppelComponent {
  readonly initiator = input(false);
  readonly zaaktypeUUID = input<string | null | undefined>(null);
  readonly sideNav = input.required<MatDrawer>();
  readonly allowPersoon = input<boolean>();
  readonly allowBedrijf = input<boolean>();
  readonly klantGegevens = output<KlantGegevens>();
}
