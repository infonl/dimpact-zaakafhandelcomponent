/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, effect, inject, signal } from "@angular/core";
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatCheckboxModule } from "@angular/material/checkbox";
import {
  MAT_DIALOG_DATA,
  MatDialogModule,
  MatDialogRef,
} from "@angular/material/dialog";
import { MatDividerModule } from "@angular/material/divider";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import { MatProgressSpinnerModule } from "@angular/material/progress-spinner";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import { injectMutation } from "@tanstack/angular-query-experimental";
import {
  isPickedDate,
  isSameOrAfter,
  now,
  PickedDate,
  startOfDay,
  toApiDate,
  today,
} from "../../date-time";
import { PlanItemsService } from "../../plan-items/plan-items.service";
import { trackControl } from "../../shared/form/control-state";
import { ZacDate } from "../../shared/form/date/date";
import { FormHelper } from "../../shared/form/helpers";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenService } from "../zaken.service";

@Component({
  imports: [
    I18nKeyPipe,
    ReactiveFormsModule,
    MatToolbarModule,
    MatIconModule,
    MatButtonModule,
    MatDividerModule,
    MatDialogModule,
    MatCheckboxModule,
    MatExpansionModule,
    MatFormFieldModule,
    MatProgressSpinnerModule,
    TranslatePipe,
    ZacDate,
  ],
  standalone: true,
  templateUrl: "./zaak-brondatum-zetten-dialog.component.html",
  styleUrl: "./zaak-brondatum-zetten-dialog.component.less",
})
export class ZaakBrondatumZettenDialogComponent {
  private readonly dialogRef = inject(
    MatDialogRef<ZaakBrondatumZettenDialogComponent>,
  );
  public readonly data = inject(MAT_DIALOG_DATA) as {
    zaak: GeneratedType<"RestZaak">;
    planItem?: GeneratedType<"RestPlanItem">;
  };
  private readonly formBuilder = inject(FormBuilder);
  private readonly zakenService = inject(ZakenService);
  private readonly planItemsService = inject(PlanItemsService);
  private readonly translateService = inject(TranslateService);

  protected readonly brondatumLabel = this.data.zaak.resultaat?.resultaattype
    ?.isDatumKenmerkVerplicht
    ? this.data.zaak.resultaat.resultaattype.datumKenmerkOmschrijving
    : undefined;

  private readonly zaakEinddatum = this.data.zaak.einddatum
    ? startOfDay(this.data.zaak.einddatum)
    : null;

  form = this.formBuilder.group({
    brondatum: this.formBuilder.control<PickedDate | null>(null, [
      this.brondatumNietVoorMinimum(),
      Validators.required,
      Validators.min((this.zaakEinddatum ?? today()).valueOf()),
    ]),
  });

  private readonly readForm = trackControl(signal(this.form));
  protected readonly formValid = this.readForm((form) => form.valid);

  private readonly closeDialogWithResult = {
    onSuccess: () => this.dialogRef.close(true),
    onError: () => this.dialogRef.close(false),
  };

  protected readonly brondatumZettenMutation = injectMutation(() => ({
    ...this.zakenService.zetBrondatum(this.data.zaak.uuid),
    ...this.closeDialogWithResult,
  }));

  protected readonly planItemAfhandelenMutation = injectMutation(() => ({
    ...this.planItemsService.doUserEventListenerPlanItem(),
    ...this.closeDialogWithResult,
  }));

  constructor() {
    effect(() => {
      this.dialogRef.disableClose =
        this.brondatumZettenMutation.isPending() ||
        this.planItemAfhandelenMutation.isPending();
    });
  }

  private brondatumNietVoorMinimum(): ValidatorFn {
    return (control: AbstractControl): ValidationErrors | null => {
      const value: unknown = control.value;
      const minimum = this.zaakEinddatum ?? now();
      if (!isPickedDate(value) || isSameOrAfter(value, minimum, "day")) {
        return null;
      }
      return FormHelper.CustomErrorMessage(
        this.zaakEinddatum
          ? "msg.error.date.invalid.datum.brondatum-voor-einddatum"
          : "msg.error.date.invalid.datum.brondatum-voor-vandaag",
        {
          label:
            this.brondatumLabel ||
            this.translateService.instant("zaak.brondatum"),
        },
      );
    };
  }

  protected close() {
    this.dialogRef.close();
  }

  protected afhandelen() {
    if (!this.data.planItem) {
      this.afsluiten();
      return;
    }

    this.planItemAfhandelen(this.data.planItem);
  }

  private afsluiten() {
    const brondatum = toApiDate(this.form.value.brondatum);
    if (brondatum) {
      this.brondatumZettenMutation.mutate({ brondatum });
    }
  }

  private planItemAfhandelen(planItem: GeneratedType<"RestPlanItem">) {
    const { value } = this.form;

    this.planItemAfhandelenMutation.mutate({
      actie: "BRONDATUM_ZETTEN",
      planItemInstanceId: planItem.id,
      zaakUuid: this.data.zaak.uuid,
      brondatum: toApiDate(value.brondatum),
    });
  }
}
