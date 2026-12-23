/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, effect, inject, signal } from "@angular/core";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import {
  MAT_DIALOG_DATA,
  MatDialogModule,
  MatDialogRef,
} from "@angular/material/dialog";
import { MatDividerModule } from "@angular/material/divider";
import { MatIconModule } from "@angular/material/icon";
import { MatProgressSpinnerModule } from "@angular/material/progress-spinner";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe } from "@ngx-translate/core";
import { injectMutation } from "@tanstack/angular-query-experimental";
import { trackControl } from "../../shared/form/control-state";
import { ZacTextarea } from "../../shared/form/textarea/textarea";
import { GeneratedType } from "../../shared/utils/generated-types";
import { required } from "../../shared/utils/required";
import { ZakenService } from "../zaken.service";

@Component({
  imports: [
    ReactiveFormsModule,
    MatToolbarModule,
    MatIconModule,
    MatButtonModule,
    MatDividerModule,
    MatDialogModule,
    MatProgressSpinnerModule,
    TranslatePipe,
    ZacTextarea,
  ],
  standalone: true,
  templateUrl: "./zaak-ontkoppelen-dialog.component.html",
})
export class ZaakOntkoppelenDialogComponent {
  protected readonly dialogRef =
    inject<MatDialogRef<ZaakOntkoppelenDialogComponent>>(MatDialogRef);
  private readonly data =
    inject<Omit<GeneratedType<"RestZaakUnlinkData">, "reden">>(MAT_DIALOG_DATA);
  private readonly zakenService = inject(ZakenService);
  private readonly formBuilder = inject(FormBuilder);

  protected readonly form = this.formBuilder.group({
    reden: this.formBuilder.control<string>("", [
      Validators.required,
      Validators.maxLength(100),
    ]),
  });

  private readonly readForm = trackControl(signal(this.form));
  protected readonly formInvalid = this.readForm((form) => form.invalid);

  protected readonly ontkoppelZaakMutation = injectMutation(() => ({
    ...this.zakenService.ontkoppelZaak(),
    onSuccess: () => this.dialogRef.close(true),
  }));

  constructor() {
    effect(() => {
      this.dialogRef.disableClose = this.ontkoppelZaakMutation.isPending();
    });
  }

  protected ontkoppel() {
    this.ontkoppelZaakMutation.mutate({
      ...this.data,
      reden: required(this.form.value.reden, "reden"),
    });
  }
}
