/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { MatSidenav } from "@angular/material/sidenav";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { DocumentZoekObject } from "../../model/documenten/document-zoek-object";
import { TaakZoekObject } from "../../model/taken/taak-zoek-object";
import { ZaakZoekObject } from "../../model/zaken/zaak-zoek-object";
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
  ): ZaakZoekObject {
    return zoekObject as ZaakZoekObject;
  }

  protected getTaakZoekObject(
    zoekObject: GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject">,
  ): TaakZoekObject {
    return zoekObject as TaakZoekObject;
  }

  protected getDocumentZoekObject(
    zoekObject: GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject">,
  ): DocumentZoekObject {
    return zoekObject as DocumentZoekObject;
  }
}
