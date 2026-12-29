/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { MatSidenav } from "@angular/material/sidenav";
import { TranslatePipe } from "@ngx-translate/core";
import { DatumPipe } from "../../../shared/pipes/datum.pipe";
import { I18nKeyPipe } from "../../../shared/pipes/i18n-key.pipe";
import { StaticTextComponent } from "../../../shared/static-text/static-text.component";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ZaakIdentificatieComponent } from "../../../shared/zaak-identificatie/zaak-identificatie.component";
import { ZoekObjectLinkComponent } from "../zoek-object-link/zoek-object-link.component";
import { ZoekObjectComponent } from "../zoek-object/zoek-object-component";

@Component({
  selector: "zac-document-zoek-object",
  imports: [
    ZaakIdentificatieComponent,
    I18nKeyPipe,
    ZoekObjectLinkComponent,
    StaticTextComponent,
    DatumPipe,
    TranslatePipe,
  ],
  standalone: true,
  templateUrl: "./document-zoek-object.component.html",
  styleUrl: "../zoek-object/zoek-object.component.less",
})
export class DocumentZoekObjectComponent extends ZoekObjectComponent {
  readonly document = input.required<GeneratedType<"RestDocumentZoekObject">>();
  readonly sideNav = input.required<MatSidenav>();
}
