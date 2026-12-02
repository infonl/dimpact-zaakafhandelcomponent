/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, inject, input } from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatDialog } from "@angular/material/dialog";
import { MatIconModule } from "@angular/material/icon";
import { MatTableModule } from "@angular/material/table";
import { MatTooltipModule } from "@angular/material/tooltip";
import { TranslatePipe } from "@ngx-translate/core";
import { injectMutation } from "@tanstack/angular-query-experimental";
import {
  ConfirmDialogComponent,
  ConfirmDialogData,
} from "../../../shared/confirm-dialog/confirm-dialog.component";
import { dialogWrite } from "../../../shared/dialog/dialog-write";
import { TypedMatCellDefDirective } from "../../../shared/directives/typed-mat-cell-def.directive";
import { EmptyPipe } from "../../../shared/pipes/empty.pipe";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ReferentieTabelService } from "../../referentie-tabel.service";
import {
  ReferentieTabelValueDialogComponent,
  ReferentieTabelValueDialogData,
} from "./referentie-tabel-value-dialog/referentie-tabel-value-dialog.component";

@Component({
  standalone: true,
  selector: "zac-referentie-tabel-item",
  templateUrl: "./referentie-tabel-item.component.html",
  styleUrls: ["./referentie-tabel-item.component.less"],
  imports: [
    MatTableModule,
    TypedMatCellDefDirective,
    MatButtonModule,
    MatIconModule,
    MatTooltipModule,
    TranslatePipe,
    EmptyPipe,
  ],
})
export class ReferentieTabelItemComponent {
  readonly tabel = input.required<GeneratedType<"RestReferenceTable">>();

  protected readonly columns = ["index", "name", "actions"] as const;

  private readonly service = inject(ReferentieTabelService);
  private readonly dialog = inject(MatDialog);

  private readonly deleteValueIntent = computed(() =>
    this.service.deleteReferentieTabelValue(this.tabel()),
  );
  private readonly deleteValueMutation = injectMutation(
    () => this.deleteValueIntent().mutationOptions,
  );

  protected addValue() {
    this.dialog.open<
      ReferentieTabelValueDialogComponent,
      ReferentieTabelValueDialogData,
      boolean
    >(ReferentieTabelValueDialogComponent, {
      data: { tabel: this.tabel() },
      width: "500px",
      autoFocus: "input:not([disabled])",
    });
  }

  protected editValue(value: GeneratedType<"RestReferenceTableValue">) {
    this.dialog.open<
      ReferentieTabelValueDialogComponent,
      ReferentieTabelValueDialogData,
      boolean
    >(ReferentieTabelValueDialogComponent, {
      data: { tabel: this.tabel(), value },
      width: "500px",
      autoFocus: "input:not([disabled])",
    });
  }

  protected deleteValue(value: GeneratedType<"RestReferenceTableValue">) {
    this.dialog.open(ConfirmDialogComponent, {
      data: new ConfirmDialogData(
        {
          key: "msg.referentietabel.waarde-verwijderen-bevestigen",
          args: { value: value.name },
        },
        dialogWrite(this.deleteValueMutation, () =>
          this.deleteValueIntent().body(value),
        ),
      ),
    });
  }
}
