/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { InformatieobjectenCardComponent } from "../informatieobjecten-card/informatieobjecten-card.component";
import {
  DashboardCard,
  SignaleringDashboardCard,
} from "../model/dashboard-card";
import { DashboardCardType } from "../model/dashboard-card-type";
import { TaakZoekenCardComponent } from "../taak-zoeken-card/taak-zoeken-card.component";
import { TakenCardComponent } from "../taken-card/taken-card.component";
import { ZaakWaarschuwingenCardComponent } from "../zaak-waarschuwingen-card/zaak-waarschuwingen-card.component";
import { ZaakZoekenCardComponent } from "../zaak-zoeken-card/zaak-zoeken-card.component";
import { ZakenCardComponent } from "../zaken-card/zaken-card.component";

@Component({
  selector: "zac-dashboard-card-content",
  imports: [
    InformatieobjectenCardComponent,
    TaakZoekenCardComponent,
    TakenCardComponent,
    ZaakWaarschuwingenCardComponent,
    ZaakZoekenCardComponent,
    ZakenCardComponent,
  ],
  templateUrl: "./dashboard-card-content.component.html",
  styleUrl: "./dashboard-card-content.component.less",
})
export class DashboardCardContentComponent {
  readonly card = input.required<DashboardCard>();

  protected readonly dashboardCardType = DashboardCardType;
  protected readonly isSignaleringCard = (
    card: DashboardCard,
  ): card is SignaleringDashboardCard =>
    card instanceof SignaleringDashboardCard;
}
