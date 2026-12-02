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
import { ZacFormActions } from "../../form/form-actions/form-actions.component";
import { ZacInput } from "../../form/input/input";
import { ZacTextarea } from "../../form/textarea/textarea";
import { DialogWrite, injectDialogWrite } from "../dialog-write";
import { GenericDialogComponent } from "../generic-dialog/generic-dialog.component";

export type RedenDialogData = {
  titleKey: string;
  icon?: string;
  label?: string;
  multiline?: boolean;
  maxlength?: number;
  melding?: string;
  uitleg?: string;
  confirmButtonActionKey?: string | null;
  cancelButtonActionKey?: string | null;
  /** The write to run with the reden on submit. */
  write?: DialogWrite<string>;
};

@Component({
  templateUrl: "./reden-dialog-form.component.html",
  standalone: true,
  imports: [
    ReactiveFormsModule,
    GenericDialogComponent,
    MatDialogActions,
    ZacFormActions,
    ZacInput,
    ZacTextarea,
  ],
})
export class RedenDialogFormComponent {
  private readonly dialogRef =
    inject<MatDialogRef<RedenDialogFormComponent>>(MatDialogRef);
  protected readonly data = inject<RedenDialogData>(MAT_DIALOG_DATA);
  private readonly formBuilder = inject(FormBuilder);

  private readonly write = injectDialogWrite(this.data.write);
  protected readonly loading = this.write.isPending;

  protected readonly label = this.data.label ?? "reden";
  protected readonly submitLabel =
    this.data.confirmButtonActionKey ?? "actie.ja";
  protected readonly cancelLabel =
    this.data.cancelButtonActionKey ?? "actie.annuleren";

  protected readonly form = this.formBuilder.group({
    reden: this.formBuilder.control<string | null>(
      null,
      this.data.maxlength
        ? [Validators.required, Validators.maxLength(this.data.maxlength)]
        : [Validators.required],
    ),
  });

  protected submit() {
    if (!this.form.valid || !this.form.dirty || this.loading()) return;

    this.write.run(this.form.controls.reden.value ?? "");
  }

  protected close() {
    if (this.loading()) return;
    this.dialogRef.close(false);
  }
}
