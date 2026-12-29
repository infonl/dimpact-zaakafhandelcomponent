/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, effect, inject } from "@angular/core";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import {
  MAT_DIALOG_DATA,
  MatDialogModule,
  MatDialogRef,
} from "@angular/material/dialog";
import { MatDividerModule } from "@angular/material/divider";
import { MatIconModule } from "@angular/material/icon";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe } from "@ngx-translate/core";
import { injectMutation } from "@tanstack/angular-query-experimental";
import { ZacFormActions } from "../../shared/form/form-actions/form-actions.component";
import { ZacInput } from "../../shared/form/input/input";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenService } from "../zaken.service";

@Component({
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatToolbarModule,
    MatIconModule,
    MatDialogModule,
    MatDividerModule,
    TranslatePipe,
    ZacInput,
    ZacFormActions,
  ],
  standalone: true,
  templateUrl: "./zaken-vrijgeven-dialog.component.html",
  styleUrl: "./zaken-vrijgeven-dialog.component.less",
})
export class ZakenVrijgevenDialogComponent {
  private readonly dialogRef = inject(MatDialogRef);
  private readonly zakenService = inject(ZakenService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly dialogData = inject<{
    zaken: GeneratedType<"RestZaakZoekObject">[];
    screenEventResourceId: string;
  }>(MAT_DIALOG_DATA);
  protected readonly data = this.dialogData.zaken;

  protected readonly mutation = injectMutation(() => ({
    ...this.zakenService.vrijgevenVanuitLijst(),
    onSuccess: () => this.dialogRef.close(true),
  }));

  constructor() {
    effect(() => {
      this.dialogRef.disableClose = this.mutation.isPending();
    });
    if (this.data.length) return;
    this.form.disable();
  }

  protected readonly form = this.formBuilder.group({
    reden: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(100),
      Validators.required,
    ]),
  });

  protected close() {
    this.dialogRef.close(false);
  }

  protected vrijgeven() {
    this.mutation.mutate({
      uuids: this.data
        .filter(({ behandelaarGebruikersnaam }) => !!behandelaarGebruikersnaam)
        .map(({ id }) => id),
      screenEventResourceId: this.dialogData.screenEventResourceId,
      reden: this.form.value.reden,
    });
  }
}
