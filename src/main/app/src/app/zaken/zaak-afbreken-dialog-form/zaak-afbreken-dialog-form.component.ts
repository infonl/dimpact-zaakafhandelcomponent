/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, inject } from "@angular/core";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import {
  MAT_DIALOG_DATA,
  MatDialogActions,
  MatDialogRef,
} from "@angular/material/dialog";
import { Observable } from "rxjs";
import {
  DialogWrite,
  injectDialogWrite,
} from "../../shared/dialog/dialog-write";
import { GenericDialogComponent } from "../../shared/dialog/generic-dialog/generic-dialog.component";
import { ZacFormActions } from "../../shared/form/form-actions/form-actions.component";
import { ZacSelect } from "../../shared/form/select/select";
import { GeneratedType } from "../../shared/utils/generated-types";

export type ZaakAfbrekenDialogData = {
  options: Observable<GeneratedType<"RestZaakbeeindigReden">[]>;
  write: DialogWrite<GeneratedType<"RestZaakbeeindigReden">>;
};

@Component({
  templateUrl: "./zaak-afbreken-dialog-form.component.html",
  standalone: true,
  imports: [
    ReactiveFormsModule,
    GenericDialogComponent,
    MatDialogActions,
    ZacFormActions,
    ZacSelect,
  ],
})
export class ZaakAfbrekenDialogFormComponent {
  private readonly dialogRef =
    inject<MatDialogRef<ZaakAfbrekenDialogFormComponent>>(MatDialogRef);
  protected readonly data = inject<ZaakAfbrekenDialogData>(MAT_DIALOG_DATA);
  private readonly formBuilder = inject(FormBuilder);

  private readonly write = injectDialogWrite(this.data.write);
  protected readonly loading = this.write.isPending;

  protected readonly form = this.formBuilder.group({
    reden:
      this.formBuilder.control<GeneratedType<"RestZaakbeeindigReden"> | null>(
        null,
        [Validators.required],
      ),
  });

  protected submit() {
    const reden = this.form.controls.reden.value;
    if (!this.form.valid || !this.form.dirty || this.loading() || !reden)
      return;

    this.write.run(reden);
  }

  protected close() {
    if (this.loading()) return;
    this.dialogRef.close(false);
  }
}
