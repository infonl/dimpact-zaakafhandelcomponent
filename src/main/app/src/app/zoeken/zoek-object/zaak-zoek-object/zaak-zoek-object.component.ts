/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { MatSidenav } from "@angular/material/sidenav";
import { DatumPipe } from "../../../shared/pipes/datum.pipe";
import { StaticTextComponent } from "../../../shared/static-text/static-text.component";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ZoekObjectLinkComponent } from "../zoek-object-link/zoek-object-link.component";
import { ZoekObjectComponent } from "../zoek-object/zoek-object-component";

@Component({
  selector: "zac-zaak-zoek-object",
  imports: [ZoekObjectLinkComponent, StaticTextComponent, DatumPipe],
  standalone: true,
  templateUrl: "./zaak-zoek-object.component.html",
  styleUrl: "../zoek-object/zoek-object.component.less",
})
export class ZaakZoekObjectComponent extends ZoekObjectComponent {
  readonly zaak = input.required<GeneratedType<"RestZaakZoekObject">>();
  readonly sideNav = input.required<MatSidenav>();
}
