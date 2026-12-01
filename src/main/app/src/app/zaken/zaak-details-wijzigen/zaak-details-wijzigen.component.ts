/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  input,
  OnInit,
  signal,
  untracked,
} from "@angular/core";
import { takeUntilDestroyed, toSignal } from "@angular/core/rxjs-interop";
import {
  FormBuilder,
  ReactiveFormsModule,
  ValidatorFn,
  Validators,
} from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatDividerModule } from "@angular/material/divider";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer, MatSidenavModule } from "@angular/material/sidenav";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { map } from "rxjs";
import { ReferentieTabelService } from "src/app/admin/referentie-tabel.service";
import { ZacCheckbox } from "src/app/shared/form/checkbox/checkbox";
import { trackControl } from "src/app/shared/form/control-state";
import { ZacDate } from "src/app/shared/form/date/date";
import { ZacInput } from "src/app/shared/form/input/input";
import { ZacSelect } from "src/app/shared/form/select/select";
import { ZacTextarea } from "src/app/shared/form/textarea/textarea";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "src/app/shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "src/app/shared/utils/generated-types";
import {
  isAfter,
  now,
  PickedDate,
  toApiDate,
  toPickedDate,
} from "../../date-time";
import { IdentityService } from "../../identity/identity.service";
import { FormHelper } from "../../shared/form/helpers";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZakenService } from "../zaken.service";

const behandelaarVerplicht: ValidatorFn = ({ value }) =>
  value
    ? null
    : FormHelper.CustomErrorMessage(
        "zaak.zaakspecifiek-geautoriseerd.behandelaar-verplicht",
      );

/** The fields of the form, by their label, with the value of the zaak that each one edits. */
const EDITED_FIELDS: {
  label: string;
  value: (zaak: GeneratedType<"RestZaak">) => unknown;
}[] = [
  { label: "groep", value: (zaak) => zaak.groep?.id },
  { label: "behandelaar", value: (zaak) => zaak.behandelaar?.username },
  { label: "communicatiekanaal", value: (zaak) => zaak.communicatiekanaal },
  { label: "startdatum", value: (zaak) => zaak.startdatum },
  { label: "einddatum-gepland", value: (zaak) => zaak.einddatumGepland },
  {
    label: "uiterlijke-einddatum-afdoening",
    value: (zaak) => zaak.uiterlijkeEinddatumAfdoening,
  },
  {
    label: "vertrouwelijkheidaanduiding",
    value: (zaak) => zaak.vertrouwelijkheidaanduiding,
  },
  { label: "omschrijving", value: (zaak) => zaak.omschrijving },
  { label: "toelichting", value: (zaak) => zaak.toelichting },
  {
    label: "is-zaakspecifiek-geautoriseerd",
    value: (zaak) => zaak.isZaakspecifiekGeautoriseerd,
  },
];

@Component({
  selector: "zac-case-details-edit",
  templateUrl: "./zaak-details-wijzigen.component.html",
  standalone: true,
  imports: [
    MatButtonModule,
    MatDividerModule,
    MatExpansionModule,
    MatFormFieldModule,
    MatIconModule,
    MatSidenavModule,
    MatToolbarModule,
    ReactiveFormsModule,
    TranslatePipe,
    ZacCheckbox,
    ZacDate,
    ZacInput,
    ZacSelect,
    ZacTextarea,
  ],
})
export class CaseDetailsEditComponent implements OnInit {
  private readonly zakenService = inject(ZakenService);
  private readonly zaakDialogService = inject(ZaakDialogService);
  private readonly referentieTabelService = inject(ReferentieTabelService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly identityService = inject(IdentityService);
  private readonly translateService = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly zaak = input.required<GeneratedType<"RestZaak">>();
  readonly loggedInUser = input.required<GeneratedType<"RestLoggedInUser">>();
  readonly sideNav = input.required<MatDrawer>();

  private readonly groupsQuery = injectQuery(() => ({
    ...this.identityService.listBehandelaarGroupsForZaaktype(
      this.zaak().zaaktype.omschrijving ?? "",
    ),
    enabled: !!this.zaak().zaaktype.omschrijving,
  }));

  protected readonly groups = computed(() => {
    const behandelaarGroups = this.groupsQuery.data();
    if (!behandelaarGroups) return [];
    const currentGroup = this.zaak().groep;
    if (
      currentGroup &&
      !behandelaarGroups.some(({ id }) => id === currentGroup.id)
    ) {
      return [currentGroup, ...behandelaarGroups];
    }
    return behandelaarGroups;
  });

  private readonly selectedGroupId = signal<string | undefined>(undefined);

  private readonly usersQuery = injectQuery(() => ({
    ...this.identityService.listUsersInGroup(this.selectedGroupId() ?? ""),
    enabled: !!this.selectedGroupId(),
  }));

  protected readonly users = computed(() => {
    const users = this.usersQuery.data() ?? [];
    const zaak = this.zaak();
    const currentBehandelaar = zaak.behandelaar;
    if (
      currentBehandelaar &&
      zaak.isZaakspecifiekGeautoriseerd &&
      this.selectedGroupId() === zaak.groep?.id &&
      !users.some(({ username }) => username === currentBehandelaar.username)
    ) {
      return [currentBehandelaar, ...users];
    }
    return users;
  });

  private isGroupPrefilled = false;
  private behandelaarPrefilledForGroupId?: string;
  protected readonly groupDisplayValue = (
    group: GeneratedType<"RestGroup">,
  ): string =>
    group.isActive === false
      ? `${group.naam ?? ""} (${this.translateService.instant("inactief").toLowerCase()})`
      : (group.naam ?? "");
  private readonly communicationChannelsQuery = injectQuery(() =>
    this.referentieTabelService.listCommunicatiekanalen(),
  );
  protected readonly communicationChannels = computed(() => {
    const channels = this.communicationChannelsQuery.data() ?? [];
    const zaakChannel = this.zaak().communicatiekanaal;
    return Array.from(
      new Set(zaakChannel ? [...channels, zaakChannel] : channels),
    );
  });
  protected confidentialityDesignations =
    VertrouwelijkaanduidingToTranslationKeyPipe.selectList;

  /** The zaak as the form was filled with it, which the form keeps while the zaak changes elsewhere. */
  private readonly openedZaak = signal<GeneratedType<"RestZaak"> | undefined>(
    undefined,
  );

  protected readonly fieldsChangedElsewhere = computed(() => {
    const openedZaak = this.openedZaak();
    if (!openedZaak) return "";
    const zaak = this.zaak();
    return EDITED_FIELDS.filter(
      ({ value }) => (value(openedZaak) ?? null) !== (value(zaak) ?? null),
    )
      .map(({ label }) => this.translateService.instant(label))
      .join(", ");
  });

  protected readonly form = this.formBuilder.group({
    groep: this.formBuilder.control<GeneratedType<"RestGroup"> | null>(null, [
      Validators.required,
    ]),
    behandelaar: this.formBuilder.control<GeneratedType<"RestUser"> | null>(
      null,
    ),
    communicatiekanaal: this.formBuilder.control<string | null>(null, [
      Validators.required,
    ]),
    startdatum: this.formBuilder.control<PickedDate | null>(now(), [
      Validators.required,
    ]),
    einddatumGepland: this.formBuilder.control<PickedDate | null>(null),
    uiterlijkeEinddatumAfdoening: this.formBuilder.control<PickedDate | null>(
      null,
    ),
    vertrouwelijkheidaanduiding: this.formBuilder.control<{
      label: string;
      value: string;
    } | null>(null, [Validators.required]),
    omschrijving: this.formBuilder.control("", [
      Validators.required,
      Validators.maxLength(80),
    ]),
    toelichting: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(1000),
    ]),
    reden: this.formBuilder.control("", [
      Validators.required,
      Validators.maxLength(80),
    ]),
    isZaakspecifiekGeautoriseerd: this.formBuilder.control(false),
  });

  protected readonly isBehandelaarRequired = toSignal(
    this.form.controls.isZaakspecifiekGeautoriseerd.valueChanges.pipe(
      map(Boolean),
    ),
    { initialValue: false },
  );

  protected readonly showZaakspecifiekGeautoriseerd = computed(() =>
    Boolean(
      this.zaak().zaaktype.zaakafhandelparameters
        ?.isZaakspecifiekAutoriseerbaar,
    ),
  );

  protected readonly updateZaakMutation = injectMutation(() =>
    this.zakenService.updateZaak(this.zaak().uuid),
  );

  /**
   * Locks the submit button for the whole save and keeps it locked after
   * success (so no second submit slips in before the sidenav closes), but
   * unlocks again on failure so the user can retry.
   */
  protected readonly isSaveLocked = computed(
    () =>
      this.updateZaakMutation.isPending() ||
      this.updateZaakMutation.isSuccess(),
  );

  private readonly readForm = trackControl(signal(this.form));
  private readonly isFormValid = this.readForm((form) => form.valid);
  private readonly isFormPristine = this.readForm((form) => form.pristine);
  private readonly selectedBehandelaar = this.readForm(
    (form) => form.controls.behandelaar.value,
  );

  protected readonly isSubmitDisabled = computed(
    () =>
      !this.isFormValid() ||
      !!this.isFormPristine() ||
      this.isSaveLocked() ||
      (this.isBehandelaarRequired() && !this.selectedBehandelaar()),
  );

  constructor() {
    effect(() => {
      const groups = this.groups();
      if (!this.groupsQuery.isSuccess() || this.isGroupPrefilled) return;
      this.isGroupPrefilled = true;

      const zaakGroupId = this.zaak().groep?.id;
      untracked(() =>
        this.form.controls.groep.setValue(
          groups.find(({ id }) => id === zaakGroupId) ?? null,
        ),
      );
    });

    effect(() => {
      const groupId = this.selectedGroupId();
      const users = this.users();
      if (
        !groupId ||
        !this.usersQuery.isSuccess() ||
        this.behandelaarPrefilledForGroupId === groupId
      )
        return;
      this.behandelaarPrefilledForGroupId = groupId;

      const zaakBehandelaarId = this.zaak().behandelaar?.username;
      untracked(() => {
        const changedUser = users.find(
          ({ username }) =>
            username === this.form.controls.behandelaar.value?.username,
        );
        const zaakUser = users.find(
          ({ username }) => username === zaakBehandelaarId,
        );
        this.form.controls.behandelaar.setValue(
          changedUser ?? zaakUser ?? null,
        );
      });
    });
  }

  ngOnInit() {
    const zaak = this.zaak();
    this.openedZaak.set(zaak);
    const dateChangesAllowed = Boolean(
      zaak.rechten.canWijzigen && zaak.rechten.canWijzigenDoorlooptijd,
    );

    if (!zaak.rechten.canWijzigen) {
      this.form.controls.communicatiekanaal.disable();
      this.form.controls.vertrouwelijkheidaanduiding.disable();
      this.form.controls.omschrijving.disable();
      this.form.controls.toelichting.disable();
    }

    if (!zaak.zaaktype.hasServicenorm) {
      this.form.controls.einddatumGepland.disable();
    }

    this.form.controls.behandelaar.disable();
    if (!zaak.rechten.canToekennen) {
      this.form.controls.groep.disable();
    }

    if (!zaak.rechten.canWijzigen) {
      this.form.controls.isZaakspecifiekGeautoriseerd.disable();
    }

    if (!dateChangesAllowed) {
      this.form.controls.startdatum.disable();
      this.form.controls.uiterlijkeEinddatumAfdoening.disable();

      if (zaak.einddatumGepland) {
        this.form.controls.einddatumGepland.disable();
      }
    }

    this.form.controls.reden.disable();
    this.form.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (!this.form.dirty || this.form.controls.reden.enabled) return;
        this.form.controls.reden.enable();
      });

    this.form.controls.isZaakspecifiekGeautoriseerd.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((isZaakspecifiekGeautoriseerd) =>
        this.setBehandelaarRequired(Boolean(isZaakspecifiekGeautoriseerd)),
      );

    this.form.patchValue({
      ...zaak,
      startdatum: toPickedDate(zaak.startdatum),
      uiterlijkeEinddatumAfdoening: toPickedDate(
        zaak.uiterlijkeEinddatumAfdoening,
      ),
      einddatumGepland: toPickedDate(zaak.einddatumGepland),
      vertrouwelijkheidaanduiding:
        this.confidentialityDesignations.find(
          ({ value }) => value === zaak.vertrouwelijkheidaanduiding,
        ) ?? null,
    });

    this.form.controls.groep.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((group) => {
        if (!group) {
          this.form.controls.behandelaar.reset();
          this.form.controls.behandelaar.disable();
          this.selectedGroupId.set(undefined);
          this.behandelaarPrefilledForGroupId = undefined;
          return;
        }

        if (zaak.rechten.canToekennen) {
          this.form.controls.behandelaar.enable();
        }

        this.selectedGroupId.set(group.id);
      });

    const { startdatum, einddatumGepland, uiterlijkeEinddatumAfdoening } = zaak;

    this.form.controls.startdatum.setValidators(
      startdatum ? [Validators.required] : [],
    );
    this.form.controls.einddatumGepland.setValidators(
      einddatumGepland ? [Validators.required] : [],
    );
    this.form.controls.uiterlijkeEinddatumAfdoening.setValidators(
      uiterlijkeEinddatumAfdoening ? [Validators.required] : [],
    );

    this.form.controls.startdatum.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.validateDates("startdatum"));
    this.form.controls.einddatumGepland.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.validateDates("einddatumGepland"));
    this.form.controls.uiterlijkeEinddatumAfdoening.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.validateDates("uiterlijkeEinddatumAfdoening"));
  }

  private setBehandelaarRequired(isRequired: boolean) {
    const behandelaar = this.form.controls.behandelaar;
    const validators = [behandelaarVerplicht, Validators.required];
    if (isRequired) {
      behandelaar.addValidators(validators);
    } else {
      behandelaar.removeValidators(validators);
    }
    behandelaar.updateValueAndValidity();
  }

  private validateDates(
    changedField:
      | "startdatum"
      | "einddatumGepland"
      | "uiterlijkeEinddatumAfdoening",
  ) {
    const { startdatum, einddatumGepland, uiterlijkeEinddatumAfdoening } =
      this.form.getRawValue();
    const changedControl = this.form.controls[changedField];

    this.form.controls.startdatum.setErrors(null);
    this.form.controls.einddatumGepland.setErrors(null);
    this.form.controls.uiterlijkeEinddatumAfdoening.setErrors(null);

    if (
      startdatum &&
      einddatumGepland &&
      isAfter(startdatum, einddatumGepland)
    ) {
      changedControl.setErrors(
        FormHelper.CustomErrorMessage(
          "msg.error.date.invalid.datum.start-na-streef",
        ),
      );
    }

    if (
      startdatum &&
      uiterlijkeEinddatumAfdoening &&
      isAfter(startdatum, uiterlijkeEinddatumAfdoening)
    ) {
      changedControl.setErrors(
        FormHelper.CustomErrorMessage(
          "msg.error.date.invalid.datum.start-na-fatale",
        ),
      );
    }

    if (
      einddatumGepland &&
      uiterlijkeEinddatumAfdoening &&
      isAfter(einddatumGepland, uiterlijkeEinddatumAfdoening)
    ) {
      changedControl.setErrors(
        FormHelper.CustomErrorMessage(
          "msg.error.date.invalid.datum.streef-na-fatale",
        ),
      );
    }

    [
      this.form.controls.startdatum,
      this.form.controls.einddatumGepland,
      this.form.controls.uiterlijkeEinddatumAfdoening,
    ].forEach((control) => {
      if (!control.errors) {
        control.updateValueAndValidity({ emitEvent: false });
      }
    });

    // reset() clears dirty/touched state, so mat-error would not show even if the
    // control is invalid. Re-mark dirty so Angular Material renders the error message.
    changedControl.markAsDirty({ onlySelf: true });
  }

  protected onSubmit() {
    if (this.isSaveLocked()) {
      return;
    }

    const value = this.form.getRawValue();
    const isLiftingZaakspecifiekeAutorisatie =
      this.zaak().isZaakspecifiekGeautoriseerd &&
      !value.isZaakspecifiekGeautoriseerd;

    if (!isLiftingZaakspecifiekeAutorisatie) {
      this.save(value.isZaakspecifiekGeautoriseerd || undefined);
      return;
    }

    this.zaakDialogService
      .openZaakspecifiekeAutorisatieOpheffen()
      .afterClosed()
      .subscribe((isConfirmed) => {
        if (isConfirmed) this.save(false);
      });
  }

  private save(isZaakspecifiekGeautoriseerd: boolean | undefined) {
    const value = this.form.getRawValue();
    this.updateZaakMutation.mutate(
      {
        reden: value.reden ?? "",
        isBehandelaarVrijgegeven:
          !value.behandelaar &&
          (this.form.controls.behandelaar.dirty ||
            value.groep?.id !== this.zaak().groep?.id),
        zaak: {
          groep: value.groep ?? undefined,
          behandelaar: value.behandelaar ?? undefined,
          communicatiekanaal: value.communicatiekanaal ?? undefined,
          vertrouwelijkheidaanduiding: value.vertrouwelijkheidaanduiding?.value,
          startdatum: toApiDate(value.startdatum),
          einddatumGepland: toApiDate(value.einddatumGepland),
          uiterlijkeEinddatumAfdoening: toApiDate(
            value.uiterlijkeEinddatumAfdoening,
          ),
          omschrijving: value.omschrijving ?? "",
          toelichting: value.toelichting ?? undefined,
          isZaakspecifiekGeautoriseerd,
        },
      },
      {
        onSuccess: () => {
          void this.sideNav().close();
        },
        onError: (error) => {
          console.error(
            this.translateService.instant(
              "console.error.case-details-change.editing",
            ),
            error,
          );
        },
      },
    );
  }
}
