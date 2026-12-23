/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  effect,
  inject,
  input,
  output,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatDividerModule } from "@angular/material/divider";
import { MatExpansionPanelActionRow } from "@angular/material/expansion";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer } from "@angular/material/sidenav";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "src/app/shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { UtilService } from "../../core/service/util.service";
import { now, PickedDate, toApiDate } from "../../date-time";
import { IdentityService } from "../../identity/identity.service";
import { ZacCheckbox } from "../../shared/form/checkbox/checkbox";
import { ZacDate } from "../../shared/form/date/date";
import { ZacFile } from "../../shared/form/file/file";
import { ZacFormActions } from "../../shared/form/form-actions/form-actions.component";
import { ZacInput } from "../../shared/form/input/input";
import { ZacSelect } from "../../shared/form/select/select";
import { PostBody } from "../../shared/http/http-client";
import { toDocumentFormData } from "../../shared/utils/file-upload";
import { GeneratedType } from "../../shared/utils/generated-types";
import { required } from "../../shared/utils/required";
import { InformatieObjectenService } from "../informatie-objecten.service";
import { InformatieobjectStatus } from "../model/informatieobject-status.enum";

@Component({
  selector: "zac-informatie-object-add",
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDividerModule,
    MatExpansionPanelActionRow,
    MatFormFieldModule,
    MatIconModule,
    MatToolbarModule,
    TranslatePipe,
    ZacCheckbox,
    ZacDate,
    ZacFormActions,
    ZacInput,
    ZacFile,
    ZacSelect,
  ],
  standalone: true,
  templateUrl: "./informatie-object-add.component.html",
})
export class InformatieObjectAddComponent {
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly utilService = inject(UtilService);
  private readonly configuratieService = inject(ConfiguratieService);
  private readonly identityService = inject(IdentityService);
  private readonly formBuilder = inject(FormBuilder);

  protected readonly infoObject =
    input<GeneratedType<"RestEnkelvoudigInformatieObjectVersieGegevens">>();
  readonly sideNav = input.required<MatDrawer>();
  readonly zaakUuid = input.required<string>();
  readonly taakId = input<string | null>();

  protected readonly document =
    output<GeneratedType<"RestEnkelvoudigInformatieobject">>();

  private readonly defaultTaalQuery = injectQuery(() =>
    this.configuratieService.readDefaultTaal(),
  );

  protected createDocumentMutation = injectMutation(() => ({
    ...this.informatieObjectenService.createEnkelvoudigInformatieobject(
      this.zaakUuid(),
      this.taakId() ?? this.zaakUuid(),
      !!this.taakId(),
    ),
    onSuccess: (document) => {
      this.document.emit(document);
      if (this.form.controls.addOtherInfoObject.value) {
        const oldValues = this.form.getRawValue();
        oldValues.titel = null;
        oldValues.bestand = null;
        this.form.reset(oldValues);
        this.createDocumentMutation.reset();
        return;
      }
      this.resetAndClose();
    },
  }));

  protected readonly informatieobjectStatussen =
    this.utilService.getEnumAsSelectListExceptFor(
      "informatieobject.status",
      InformatieobjectStatus,
      [InformatieobjectStatus.GEARCHIVEERD],
    );

  protected readonly vertrouwelijkheidsAanduidingen =
    VertrouwelijkaanduidingToTranslationKeyPipe.selectList;

  private readonly informatieObjectTypesQuery = injectQuery(() =>
    this.informatieObjectenService.listInformatieobjecttypesForZaak(
      this.zaakUuid(),
    ),
  );
  protected readonly informatieObjectTypes = computed(
    () => this.informatieObjectTypesQuery.data() ?? [],
  );

  protected readonly talenQuery = injectQuery(() =>
    this.configuratieService.listTalen(),
  );

  protected readonly form = this.formBuilder.group({
    bestand: this.formBuilder.control<File | null>(null, []),
    titel: this.formBuilder.control<string | null>(null, [
      Validators.required,
      Validators.maxLength(100),
    ]),
    beschrijving: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(100),
    ]),
    taal: this.formBuilder.control<GeneratedType<"RestTaal"> | null>(null, [
      Validators.required,
    ]),
    status: this.formBuilder.control<
      (typeof this.informatieobjectStatussen)[number] | null
    >(null, [Validators.required]),
    creatiedatum: this.formBuilder.control<PickedDate | null>(now(), [
      Validators.required,
    ]),
    verzenddatum: this.formBuilder.control<PickedDate | null>(null),
    ontvangstdatum: this.formBuilder.control<PickedDate | null>(null),
    informatieobjectType:
      this.formBuilder.control<GeneratedType<"RestInformatieobjecttype"> | null>(
        null,
        [Validators.required],
      ),
    vertrouwelijkheidaanduiding: this.formBuilder.control<
      (typeof this.vertrouwelijkheidsAanduidingen)[number] | null
    >(null, [Validators.required]),
    auteur: this.formBuilder.control<string | null>(null, [
      Validators.required,
      Validators.maxLength(200),
    ]),
    addOtherInfoObject: this.formBuilder.control(false, []),
  });

  private readonly loggedInUserQuery = injectQuery(() =>
    this.identityService.readLoggedInUser(),
  );

  constructor() {
    effect(() => {
      this.form.controls.auteur.setValue(
        this.loggedInUserQuery.data()?.naam ?? null,
      );
    });

    effect(() => {
      this.form.controls.taal.setValue(this.defaultTaalQuery.data() ?? null);
    });

    this.form.controls.ontvangstdatum.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((value) => {
        if (!value && this.form.controls.verzenddatum.disabled) {
          this.form.controls.status.enable();
          this.form.controls.verzenddatum.enable();
          return;
        }

        if (value && this.form.controls.verzenddatum.enabled) {
          this.form.controls.status.disable();
          this.form.controls.verzenddatum.disable();
          this.form.controls.status.setValue(
            this.informatieobjectStatussen.find(
              (option) =>
                option.value.toLowerCase() ===
                InformatieobjectStatus.DEFINITIEF,
            ) ?? null,
          );
          return;
        }
      });

    this.form.controls.verzenddatum.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((value) => {
        if (!value && this.form.controls.ontvangstdatum.disabled) {
          this.form.controls.ontvangstdatum.enable();
          return;
        }

        if (value && this.form.controls.ontvangstdatum.enabled) {
          this.form.controls.ontvangstdatum.disable();
        }
      });

    this.form.controls.bestand.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((value) => {
        this.form.controls.titel.setValue(
          value?.name.replace(/\.[^/.]+$/, "") || "",
        );
      });

    this.form.controls.informatieobjectType.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((value) => {
        if (!value) {
          return;
        }

        this.form.controls.vertrouwelijkheidaanduiding.setValue(
          this.vertrouwelijkheidsAanduidingen.find(
            (option) => option.value === value.vertrouwelijkheidaanduiding,
          ) ?? null,
        );
      });
  }

  protected submit() {
    const value = this.form.getRawValue();
    const payload = {
      bestand: value.bestand,
      bestandsnaam: value.bestand?.name,
      formaat: value.bestand?.type,
      titel: required(value.titel, "titel"),
      beschrijving: value.beschrijving,
      informatieobjectTypeUUID: required(
        value.informatieobjectType,
        "informatieobjectType",
      ).uuid,
      status: value.status?.value as unknown as GeneratedType<"StatusEnum">,
      vertrouwelijkheidaanduiding: value.vertrouwelijkheidaanduiding?.value,
      creatiedatum: toApiDate(value.creatiedatum),
      verzenddatum: toApiDate(value.verzenddatum),
      ontvangstdatum: toApiDate(value.ontvangstdatum),
      taal: required(value.taal, "taal").code,
      auteur: required(value.auteur, "auteur"),
    };
    const formData = toDocumentFormData(payload);

    this.createDocumentMutation.mutate(
      formData as unknown as PostBody<"/rest/informatieobjecten/informatieobject/{zaakUuid}/{documentReferenceId}">,
    );
  }

  protected resetAndClose() {
    void this.sideNav().close();
    this.form.reset();
  }
}
