/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, inject, signal } from "@angular/core";
import { MatCardModule } from "@angular/material/card";
import { MatSidenavModule } from "@angular/material/sidenav";
import { ActivatedRoute } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";
import { KlantContactmomentenTabelComponent } from "../../contactmomenten/klant-contactmomenten-tabel/klant-contactmomenten-tabel.component";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { KlantZakenTabelComponent } from "../klant-zaken-tabel/klant-zaken-tabel.component";

@Component({
  imports: [
    MatSidenavModule,
    MatCardModule,
    TranslatePipe,
    DatumPipe,
    StaticTextComponent,
    KlantZakenTabelComponent,
    KlantContactmomentenTabelComponent,
  ],
  standalone: true,
  templateUrl: "./persoon-view.component.html",
  styleUrl: "./persoon-view.component.less",
})
export class PersoonViewComponent {
  private readonly route = inject(ActivatedRoute);

  protected readonly persoon = signal<GeneratedType<"RestPersoon"> | null>(
    null,
  );

  constructor() {
    this.route.data.subscribe((data) => {
      this.persoon.set(data.persoon as GeneratedType<"RestPersoon"> | null);
    });
  }
}
