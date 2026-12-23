/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, effect, inject, signal } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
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
import {
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import {
  isPickedDate,
  isSameOrAfter,
  now,
  PickedDate,
  toApiDate,
  today,
} from "../../date-time";
import { injectContactEmail } from "../../klanten/inject-contact-email";
import { MailtemplateService } from "../../mailtemplate/mailtemplate.service";
import { PlanItemsService } from "../../plan-items/plan-items.service";
import { trackControl } from "../../shared/form/control-state";
import { ZacDate } from "../../shared/form/date/date";
import { FormHelper } from "../../shared/form/helpers";
import { ZacInput } from "../../shared/form/input/input";
import { ZacSelect } from "../../shared/form/select/select";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { CustomValidators } from "../../shared/validators/customValidators";
import { injectAfzenders } from "../inject-afzenders";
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
    StaticTextComponent,
    ZacSelect,
    EmptyPipe,
    ZacInput,
    ZacDate,
  ],
  standalone: true,
  templateUrl: "./zaak-afhandelen-dialog.component.html",
  styleUrl: "./zaak-afhandelen-dialog.component.less",
})
export class ZaakAfhandelenDialogComponent {
  private readonly dialogRef = inject(
    MatDialogRef<ZaakAfhandelenDialogComponent>,
  );
  public readonly data = inject(MAT_DIALOG_DATA) as {
    zaak: GeneratedType<"RestZaak">;
    planItem?: GeneratedType<"RestPlanItem">;
  };
  private readonly formBuilder = inject(FormBuilder);
  private readonly zakenService = inject(ZakenService);
  private readonly mailtemplateService = inject(MailtemplateService);
  private readonly planItemsService = inject(PlanItemsService);
  private readonly translateService = inject(TranslateService);

  private sendMailDefault: boolean;
  protected readonly contactEmailAddress = injectContactEmail(
    () => this.data.zaak,
  );

  protected readonly brondatumLabel = signal<string | null | undefined>(
    undefined,
  );

  form = this.formBuilder.group({
    resultaattype:
      this.formBuilder.control<GeneratedType<"RestResultaattype"> | null>(null),
    toelichting: this.formBuilder.control<string>(""),
    sendMail: this.formBuilder.control<boolean>(false),
    verzender:
      this.formBuilder.control<GeneratedType<"RestZaakAfzender"> | null>(null),
    ontvanger: this.formBuilder.control<string>("", [CustomValidators.email]),
    brondatum: this.formBuilder.control<PickedDate | null>(null, [
      this.brondatumNietVoorVandaag(),
      Validators.min(today().valueOf()),
    ]),
  });

  private readonly readForm = trackControl(signal(this.form));
  protected readonly formValid = this.readForm((form) => form.valid);
  protected readonly sendMail = this.readForm(
    (form) => form.controls.sendMail.value,
  );
  protected readonly resultaattype = this.readForm(
    (form) => form.controls.resultaattype.value,
  );
  protected readonly besluitVerplicht = computed(
    () =>
      !!this.resultaattype()?.isBesluitVerplicht &&
      !this.data.zaak.besluiten?.length,
  );

  protected readonly resultaattypesQuery = injectQuery(() =>
    this.zakenService.listResultaattypes(this.data.zaak.zaaktype.uuid),
  );

  protected readonly afzendersQuery = injectAfzenders(
    () => this.data.zaak.uuid,
    () => this.form.controls.verzender,
  );

  protected readonly mailtemplateQuery = injectQuery(() =>
    this.mailtemplateService.findMailtemplate(
      "ZAAK_AFGEHANDELD",
      this.data.zaak.uuid,
    ),
  );

  private readonly closeDialogWithResult = {
    onSuccess: () => this.dialogRef.close(true),
    onError: () => this.dialogRef.close(false),
  };

  protected readonly afsluitenMutation = injectMutation(() => ({
    ...this.zakenService.afsluitenMutation(this.data.zaak.uuid),
    ...this.closeDialogWithResult,
  }));

  protected readonly planItemAfhandelenMutation = injectMutation(() => ({
    ...this.planItemsService.doUserEventListenerPlanItem(),
    ...this.closeDialogWithResult,
  }));

  constructor() {
    effect(() => {
      this.dialogRef.disableClose =
        this.afsluitenMutation.isPending() ||
        this.planItemAfhandelenMutation.isPending();
    });
    const zaakafhandelparameters =
      this.data.zaak.zaaktype.zaakafhandelparameters;
    this.sendMailDefault =
      zaakafhandelparameters?.afrondenMail === "BESCHIKBAAR_AAN";

    if (!this.data.zaak.resultaat) {
      this.form.controls.resultaattype.addValidators(Validators.required);
    }
    if (this.sendMailDefault && this.data.planItem) {
      this.form.controls.sendMail.setValue(true);
      this.form.controls.verzender.addValidators(Validators.required);
      this.form.controls.ontvanger.addValidators([
        Validators.required,
        CustomValidators.email,
      ]);
    }

    this.form.controls.sendMail.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((value) => {
        if (value) {
          this.form.controls.verzender.setValidators([Validators.required]);
          this.form.controls.ontvanger.setValidators([
            Validators.required,
            CustomValidators.email,
          ]);
        } else {
          this.form.controls.verzender.clearValidators();
          this.form.controls.ontvanger.clearValidators();
        }
        this.form.controls.verzender.updateValueAndValidity();
        this.form.controls.ontvanger.updateValueAndValidity();
      });

    this.form.controls.resultaattype.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((value) => {
        if (value?.isBesluitVerplicht && !this.data.zaak.besluiten?.length) {
          this.form.controls.toelichting.disable();
          this.form.controls.sendMail.disable();
          this.form.controls.verzender.disable();
          this.form.controls.ontvanger.disable();
        } else {
          this.form.controls.toelichting.enable();
          this.form.controls.sendMail.enable();
          this.form.controls.verzender.enable();
          this.form.controls.ontvanger.enable();
        }

        if (value?.isDatumKenmerkVerplicht) {
          this.brondatumLabel.set(value.datumKenmerkOmschrijving);
        }
        this.form.controls.brondatum.updateValueAndValidity();
      });
  }

  private brondatumNietVoorVandaag(): ValidatorFn {
    return (control: AbstractControl): ValidationErrors | null => {
      const value: unknown = control.value;
      if (!isPickedDate(value) || isSameOrAfter(value, now(), "day")) {
        return null;
      }
      return FormHelper.CustomErrorMessage(
        "msg.error.date.invalid.datum.brondatum-voor-vandaag",
        {
          label:
            this.brondatumLabel() ||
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
    const { value } = this.form;
    if (!value.resultaattype) return;

    this.afsluitenMutation.mutate({
      reden: value.toelichting,
      resultaattypeUuid: value.resultaattype.id,
      brondatum: toApiDate(value.brondatum),
    });
  }

  private planItemAfhandelen(planItem: GeneratedType<"RestPlanItem">) {
    const { value } = this.form;
    const { verzender, ontvanger } = value;
    const mailtemplate = this.mailtemplateQuery.data();
    if (value.sendMail && mailtemplate && !(verzender?.mail && ontvanger)) {
      return;
    }

    const restMailGegevens =
      value.sendMail && mailtemplate && verzender?.mail && ontvanger
        ? ({
            verzender: verzender.mail,
            replyTo: verzender.replyTo,
            ontvanger,
            onderwerp: mailtemplate.onderwerp,
            body: mailtemplate.body,
            shouldCreateDocumentFromMail: true,
            vertrouwelijkheidaanduiding: "OPENBAAR",
          } satisfies GeneratedType<"RestMailGegevens">)
        : undefined;

    this.planItemAfhandelenMutation.mutate({
      actie: "ZAAK_AFHANDELEN",
      planItemInstanceId: planItem.id,
      zaakUuid: this.data.zaak.uuid,
      resultaattypeUuid:
        this.data.zaak.resultaat?.resultaattype?.id ?? value.resultaattype?.id,
      resultaatToelichting: value.toelichting,
      restMailGegevens,
      brondatum: toApiDate(value.brondatum),
    });
  }

  protected setOntvanger() {
    this.form.controls.ontvanger.setValue(this.contactEmailAddress());
  }

  protected openBesluitVastleggen() {
    this.dialogRef.close("openBesluitVastleggen");
  }
}
