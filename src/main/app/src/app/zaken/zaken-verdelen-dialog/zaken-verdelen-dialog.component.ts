/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import {
  MAT_DIALOG_DATA,
  MatDialogModule,
  MatDialogRef,
} from "@angular/material/dialog";
import { MatDividerModule } from "@angular/material/divider";
import { MatError, MatHint } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import { MatProgressSpinnerModule } from "@angular/material/progress-spinner";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { IdentityService } from "../../identity/identity.service";
import { ZacAutoComplete } from "../../shared/form/auto-complete/auto-complete";
import { trackControl } from "../../shared/form/control-state";
import { ZacInput } from "../../shared/form/input/input";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";
import { ZaakZoekObject } from "../../zoeken/model/zaken/zaak-zoek-object";
import { ZakenService } from "../zaken.service";

@Component({
  templateUrl: "zaken-verdelen-dialog.component.html",
  styleUrls: ["./zaken-verdelen-dialog.component.less"],
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatToolbarModule,
    MatIconModule,
    MatButtonModule,
    MatDividerModule,
    MatDialogModule,
    MatProgressSpinnerModule,
    MatError,
    MatHint,
    TranslatePipe,
    ZacAutoComplete,
    ZacInput,
    ZaakIdentificatieComponent,
  ],
})
export class ZakenVerdelenDialogComponent {
  private readonly dialogRef = inject(
    MatDialogRef<ZakenVerdelenDialogComponent>,
  );
  private readonly zakenService = inject(ZakenService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly identityService = inject(IdentityService);

  private readonly dialogData = inject<{
    zaken: ZaakZoekObject[];
    screenEventResourceId: string;
  }>(MAT_DIALOG_DATA);
  protected readonly data = this.dialogData.zaken;

  protected readonly zaakspecifiekGeautoriseerdeZaken = this.data.filter(
    ({ isZaakspecifiekGeautoriseerd }) => isZaakspecifiekGeautoriseerd,
  );

  protected readonly isBehandelaarRequired =
    this.zaakspecifiekGeautoriseerdeZaken.length > 0;

  protected readonly mutation = injectMutation(() => ({
    ...this.zakenService.verdelenVanuitLijst(),
    onSuccess: () => this.dialogRef.close(this.form.value),
  }));

  protected readonly form = this.formBuilder.group({
    groep: this.formBuilder.control<GeneratedType<"RestGroup"> | null>(null, [
      Validators.required,
    ]),
    medewerker: this.formBuilder.control<GeneratedType<"RestUser"> | null>(
      null,
    ),
    reden: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(100),
    ]),
  });

  private readonly readForm = trackControl(signal(this.form));
  private readonly formInvalid = this.readForm((form) => form.invalid);
  private readonly medewerkerUsername = this.readForm(
    (form) => form.controls.medewerker.value?.username,
  );

  protected readonly isDisabled = computed(
    () =>
      !!this.formInvalid() ||
      (this.isBehandelaarRequired && !this.medewerkerUsername()) ||
      this.mutation.isPending() ||
      !this.data.length,
  );

  protected readonly groupsQuery = injectMutation(() =>
    this.identityService.listBehandelaarGroupsForZaaktypesQuery(),
  );

  protected readonly noAuthorisedGroups = computed(() => {
    const groupsQuery = this.groupsQuery.data();
    return groupsQuery !== undefined && groupsQuery.length === 0;
  });

  private readonly selectedGroupId = signal<string | undefined>(undefined);

  private readonly usersQuery = injectQuery(() => ({
    ...this.identityService.listUsersInGroup(this.selectedGroupId() ?? ""),
    enabled: !!this.selectedGroupId(),
  }));

  protected readonly users = computed(() => this.usersQuery.data() ?? []);

  constructor() {
    effect(() => {
      this.dialogRef.disableClose = this.mutation.isPending();
    });

    effect(() => {
      const usersLoaded =
        !!this.selectedGroupId() && this.usersQuery.isSuccess();
      untracked(() => {
        if (usersLoaded) {
          this.form.controls.medewerker.enable();
        } else {
          this.form.controls.medewerker.disable();
        }
      });
    });

    this.groupsQuery.mutate({
      zaaktypeDescriptions: this.data.map(
        ({ zaaktypeOmschrijving }) => zaaktypeOmschrijving,
      ),
    });

    if (this.isBehandelaarRequired) {
      this.form.controls.medewerker.addValidators(Validators.required);
    }

    this.form.controls.groep.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((group) => {
        this.form.controls.medewerker.setValue(null);
        this.selectedGroupId.set(group?.id);
      });
  }

  protected close() {
    this.dialogRef.close(false);
  }

  protected verdeel() {
    this.mutation.mutate({
      uuids: this.data.map(({ id }) => id),
      screenEventResourceId: this.dialogData.screenEventResourceId,
      groepId: this.form.value.groep!.id,
      behandelaarGebruikersnaam: this.form.value.medewerker?.username,
      reden: this.form.value.reden,
    });
  }
}
