/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { MatSidenav } from "@angular/material/sidenav";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { DocumentZoekObjectComponent } from "../../zoek-object/document-zoek-object/document-zoek-object.component";
import { TaakZoekObjectComponent } from "../../zoek-object/taak-zoek-object/taak-zoek-object.component";
import { ZaakZoekObjectComponent } from "../../zoek-object/zaak-zoek-object/zaak-zoek-object.component";

@Component({
  selector: "zac-zoek-resultaat",
  imports: [
    DocumentZoekObjectComponent,
    TaakZoekObjectComponent,
    ZaakZoekObjectComponent,
  ],
  templateUrl: "./zoek-resultaat.component.html",
  styleUrl: "./zoek-resultaat.component.less",
})
export class ZoekResultaatComponent {
  readonly zoekObject =
    input.required<
      GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject">
    >();
  readonly sideNav = input.required<MatSidenav>();

  protected getZaakZoekObject(
    zoekObject: GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject">,
  ): GeneratedType<"RestZaakZoekObject"> {
    return zoekObject as GeneratedType<"RestZaakZoekObject">;
  }

  protected getTaakZoekObject(
    zoekObject: GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject">,
  ): GeneratedType<"RestTaakZoekObject"> {
    return zoekObject as GeneratedType<"RestTaakZoekObject">;
  }

  protected getDocumentZoekObject(
    zoekObject: GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject">,
  ): GeneratedType<"RestDocumentZoekObject"> {
    return zoekObject as GeneratedType<"RestDocumentZoekObject">;
  }
}
