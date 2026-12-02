/*
 * SPDX-FileCopyrightText: 2021-2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, inject } from "@angular/core";
import { MatDialogModule, MatDialogRef } from "@angular/material/dialog";
import { KlantZoekComponent } from "../../../../klanten/zoek/klanten/klant-zoek.component";
import { GeneratedType } from "../../../../shared/utils/generated-types";

@Component({
  templateUrl: "klant-zoek-dialog.component.html",
  styleUrls: ["./klant-zoek-dialog.component.less"],
  standalone: true,
  imports: [MatDialogModule, KlantZoekComponent],
})
export class KlantZoekDialog {
  readonly dialogRef =
    inject<
      MatDialogRef<
        KlantZoekDialog,
        GeneratedType<"RestBedrijf" | "RestPersoon">
      >
    >(MatDialogRef);
}
