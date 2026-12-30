/*
 * SPDX-FileCopyrightText: 2021 - 2024 Dimpact, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { NgTemplateOutlet } from "@angular/common";
import {
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  TemplateRef,
  untracked,
  viewChild,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import {
  MatDrawer,
  MatSidenav,
  MatSidenavModule,
} from "@angular/material/sidenav";
import { MatTooltipModule } from "@angular/material/tooltip";
import { Router } from "@angular/router";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "src/app/shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "src/app/shared/utils/generated-types";
import { ReferentieTabelService } from "../../admin/referentie-tabel.service";
import { BagZoekComponent } from "../../bag/bag-zoek/bag-zoek.component";
import { UtilService } from "../../core/service/util.service";
import { now, PickedDate, toApiDate } from "../../date-time";
import { IdentityService } from "../../identity/identity.service";
import { KlantenService } from "../../klanten/klanten.service";
import { KlantKoppelComponent } from "../../klanten/koppel/klanten/klant-koppel/klant-koppel.component";
import { ZacAutoComplete } from "../../shared/form/auto-complete/auto-complete";
import { trackControl } from "../../shared/form/control-state";
import { ZacDate } from "../../shared/form/date/date";
import { ZacInput } from "../../shared/form/input/input";
import { ZacSelect } from "../../shared/form/select/select";
import { ZacTextarea } from "../../shared/form/textarea/textarea";
import { BackButtonDirective } from "../../shared/navigation/back-button.directive";
import {
  BSN_LENGTH,
  VESTIGINGSNUMMER_LENGTH,
} from "../../shared/utils/constants";
import { BetrokkeneIdentificatie } from "../model/betrokkeneIdentificatie";
import { ZakenService } from "../zaken.service";
import {
  initiatorAllowedByZaaktype,
  ZaakCreateKoppeling,
  zaaktypenForKoppeling,
} from "./zaak-create-koppeling";

@Component({
  selector: "zac-zaak-create",
  imports: [
    BackButtonDirective,
    NgTemplateOutlet,
    ReactiveFormsModule,
    MatSidenavModule,
    MatButtonModule,
    MatExpansionModule,
    MatFormFieldModule,
    MatIconModule,
    MatTooltipModule,
    TranslatePipe,
    KlantKoppelComponent,
    BagZoekComponent,
    ZacAutoComplete,
    ZacDate,
    ZacInput,
    ZacSelect,
    ZacTextarea,
  ],
  standalone: true,
  templateUrl: "./zaak-create.component.html",
  styleUrl: "./zaak-create.component.less",
})
export class ZaakCreateComponent {
  private readonly zakenService = inject(ZakenService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly identityService = inject(IdentityService);
  private readonly translateService = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly klantenService = inject(KlantenService);
  private readonly referentieTabelService = inject(ReferentieTabelService);
  private readonly queryClient = inject(QueryClient);
  private readonly utilService = inject(UtilService);

  readonly koppeling = input<ZaakCreateKoppeling | null>(null);
  /**
   * Drawer of the embedding component in which the pickers open, instead of the drawer of this component.
   * The embedding component renders {@link sideActions} in it.
   */
  readonly hostSidenav = input<MatDrawer | null>(null);
  readonly zaakCreated = output<string>();
  readonly cancelled = output();

  static DEFAULT_CHANNEL = "E-formulier";

  private readonly ownSidenav = viewChild(MatSidenav);
  protected readonly actionsSidenav = computed(() => {
    const sidenav = this.hostSidenav() ?? this.ownSidenav();
    if (!sidenav) {
      throw new Error("There is no side panel to show the actions in");
    }
    return sidenav;
  });
  readonly sideActions =
    viewChild.required<TemplateRef<unknown>>("sideActions");

  protected readonly activeSideAction = signal<string | null>(null);

  private readonly inboxProductaanvraag = this.router.currentNavigation()
    ?.extras.state?.inboxProductaanvraag as
    GeneratedType<"RestInboxProductaanvraag"> | undefined;

  private readonly appliedZaaktypeSettings = signal<
    GeneratedType<"RestZaaktypeAanmaakInstellingen"> | undefined
  >(undefined);

  private readonly groupsQuery = injectQuery(() => ({
    ...this.identityService.listBehandelaarGroupsForZaaktype(
      this.appliedZaaktypeSettings()?.omschrijving ?? "",
    ),
    enabled: !!this.appliedZaaktypeSettings()?.omschrijving,
  }));

  protected readonly groups = computed(() => this.groupsQuery.data() ?? []);

  private readonly selectedGroupId = signal<string | undefined>(undefined);

  private readonly usersQuery = injectQuery(() => ({
    ...this.identityService.listUsersInGroup(this.selectedGroupId() ?? ""),
    enabled: !!this.selectedGroupId(),
  }));

  protected readonly users = computed(() => this.usersQuery.data() ?? []);

  private groupPrefilledForCaseType?: GeneratedType<"RestZaaktypeAanmaakInstellingen">;
  private readonly caseTypesQuery = injectQuery(() =>
    this.zakenService.listZaaktypesForCreationQuery(),
  );
  protected readonly caseTypes = computed(() =>
    zaaktypenForKoppeling(this.caseTypesQuery.data() ?? [], this.koppeling()),
  );
  private readonly copiedInitiator = signal<
    (GeneratedType<"BetrokkeneIdentificatie"> & { naam?: string | null }) | null
  >(null);
  protected readonly initiatorNotCopied = signal(false);
  private readonly communicationChannelsQuery = injectQuery(() =>
    this.referentieTabelService.listCommunicatiekanalen(
      Boolean(this.inboxProductaanvraag),
    ),
  );
  protected readonly communicationChannels = computed(
    () => this.communicationChannelsQuery.data() ?? [],
  );
  private isCommunicationChannelPrefilled = false;
  protected confidentialityNotices =
    VertrouwelijkaanduidingToTranslationKeyPipe.selectList;

  protected createZaakMutation = injectMutation(() => ({
    ...this.zakenService.createZaak(),
    onSuccess: ({ identificatie }) => this.zaakCreated.emit(identificatie),
  }));

  protected readonly form = this.formBuilder.group({
    zaaktype:
      this.formBuilder.control<GeneratedType<"RestZaaktypeKeuze"> | null>(
        null,
        [Validators.required],
      ),
    initiatorIdentificatie: this.formBuilder.control<
      GeneratedType<"BetrokkeneIdentificatie"> | null | undefined
    >(null),
    startdatum: this.formBuilder.control<PickedDate | null>(now(), [
      Validators.required,
    ]),
    bagObjecten: this.formBuilder.control<GeneratedType<"RestBagObject">[]>([]),
    groep: this.formBuilder.control<
      GeneratedType<"RestGroup"> | null | undefined
    >(null, [Validators.required]),
    behandelaar: this.formBuilder.control<
      GeneratedType<"RestUser"> | null | undefined
    >(null),
    communicatiekanaal: this.formBuilder.control("", [Validators.required]),
    vertrouwelijkheidaanduiding: this.formBuilder.control<
      (typeof this.confidentialityNotices)[number] | null | undefined
    >(null, [Validators.required]),
    omschrijving: this.formBuilder.nonNullable.control("", [
      Validators.maxLength(80),
      Validators.required,
    ]),
    toelichting: this.formBuilder.control("", [Validators.maxLength(1000)]),
  });

  private readonly readForm = trackControl(signal(this.form));
  protected readonly isFormValid = this.readForm((form) => form.valid);

  private readonly readZaaktype = trackControl(
    signal(this.form.controls.zaaktype),
  );
  protected readonly zaaktype = this.readZaaktype((control) => control.value);

  private readonly zaaktypeSettingsQuery = injectQuery(() => ({
    ...this.zakenService.readZaaktypeForCreationQuery(
      this.zaaktype()?.uuid ?? "",
    ),
    enabled: !!this.zaaktype()?.uuid,
  }));

  protected readonly zaaktypeSettings = computed(() => {
    const zaaktypeSettings = this.zaaktypeSettingsQuery.data();
    const chosenZaaktypeUuid = this.zaaktype()?.uuid;
    return chosenZaaktypeUuid && zaaktypeSettings?.uuid === chosenZaaktypeUuid
      ? zaaktypeSettings
      : undefined;
  });

  private lastSeenZaaktypeSettings?: GeneratedType<"RestZaaktypeAanmaakInstellingen">;

  protected readonly areZaaktypeSettingsApplied = computed(() => {
    const zaaktypeSettings = this.zaaktypeSettings();
    return (
      !!zaaktypeSettings && this.appliedZaaktypeSettings() === zaaktypeSettings
    );
  });

  private readonly readInitiator = trackControl(
    signal(this.form.controls.initiatorIdentificatie),
  );
  readonly hasInitiator = this.readInitiator((control) => !!control.value);

  private readonly readBagObjecten = trackControl(
    signal(this.form.controls.bagObjecten),
  );
  readonly hasBagObject = this.readBagObjecten(
    (control) => Array.isArray(control.value) && control.value.length > 0,
  );

  protected readonly canAddInitiator = computed(() => {
    const zaaktypeSettings = this.zaaktypeSettings();
    if (!zaaktypeSettings) return false;

    const { isBrpKoppelenEnabled, isKvkKoppelenEnabled } = zaaktypeSettings;

    return Boolean(isBrpKoppelenEnabled || isKvkKoppelenEnabled);
  });

  constructor() {
    this.form.controls.groep.disable();
    this.form.controls.behandelaar.disable();
    this.form.controls.initiatorIdentificatie.disable();

    effect(() => {
      const channels = this.communicationChannels();
      if (
        !this.communicationChannelsQuery.isSuccess() ||
        this.isCommunicationChannelPrefilled
      )
        return;
      this.isCommunicationChannelPrefilled = true;

      if (!channels.includes(ZaakCreateComponent.DEFAULT_CHANNEL)) return;
      untracked(() =>
        this.form.controls.communicatiekanaal.setValue(
          ZaakCreateComponent.DEFAULT_CHANNEL,
        ),
      );
    });

    this.form.controls.zaaktype.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((caseType) => {
        if (caseType?.uuid) return;
        this.applyInitiatorSettings();
      });

    effect(() => {
      const zaaktypeSettings = this.zaaktypeSettings();
      if (zaaktypeSettings === this.lastSeenZaaktypeSettings) return;
      this.lastSeenZaaktypeSettings = zaaktypeSettings;
      if (!zaaktypeSettings) return;

      untracked(() => this.applyZaaktypeSettings(zaaktypeSettings));
    });

    this.form.controls.groep.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((value) => {
        if (!value) {
          this.form.controls.behandelaar.setValue(null);
          this.form.controls.behandelaar.disable();
          this.selectedGroupId.set(undefined);
          return;
        }
        if (!value.id) return;

        this.selectedGroupId.set(value.id);
        void this.prefillBehandelaar(value.id);
      });

    effect(() => {
      const caseType = this.appliedZaaktypeSettings();
      const groups = this.groupsQuery.data();
      if (!caseType || !groups || this.groupPrefilledForCaseType === caseType)
        return;
      this.groupPrefilledForCaseType = caseType;

      const defaultGroup = groups.find(
        ({ id }) => id === caseType.defaultGroepId,
      );
      untracked(() => this.form.controls.groep.setValue(defaultGroup));
    });

    void this.handleProductRequest(this.inboxProductaanvraag);

    effect(() => {
      const caseTypes = this.caseTypes();
      if (!this.caseTypesQuery.isSuccess()) return;

      const caseType = untracked(() => this.form.controls.zaaktype.value);
      if (caseType && !caseTypes.some(({ uuid }) => uuid === caseType.uuid)) {
        untracked(() => this.form.controls.zaaktype.setValue(null));
      }
    });

    effect(() => {
      const koppeling = this.koppeling();
      if (!koppeling) return;

      untracked(
        () => void this.copyInitiator(koppeling.zaak.initiatorIdentificatie),
      );
    });
  }

  private async prefillBehandelaar(groupId: string) {
    let users: GeneratedType<"RestUser">[];
    try {
      users = await this.queryClient.query(
        this.identityService.listUsersInGroup(groupId),
      );
    } catch {
      // The query cache already shows the error dialog for a failed read.
      return;
    }
    if (this.form.controls.groep.value?.id !== groupId) return;

    this.form.controls.behandelaar.enable();
    const defaultBehandelaarId =
      this.appliedZaaktypeSettings()?.defaultBehandelaarId;
    this.form.controls.behandelaar.setValue(
      users.find(({ username }) => username === defaultBehandelaarId) ?? null,
    );
  }

  formSubmit() {
    if (!this.areZaaktypeSettingsApplied()) return;
    const value = this.form.getRawValue();
    if (!value.zaaktype) return;

    this.createZaakMutation.mutate({
      zaak: {
        ...value,
        initiatorIdentificatie: value.initiatorIdentificatie
          ? new BetrokkeneIdentificatie(value.initiatorIdentificatie)
          : null,
        vertrouwelijkheidaanduiding: value.vertrouwelijkheidaanduiding?.value,
        startdatum: toApiDate(value.startdatum),
        omschrijving: value.omschrijving,
        zaaktype: { uuid: value.zaaktype.uuid },
      },
      bagObjecten: value.bagObjecten,
      inboxProductaanvraag: this.inboxProductaanvraag,
      koppeling: this.toRestZaakAanmaakKoppeling(this.koppeling()),
    });
  }

  protected copiedInitiatorTooltip(koppeling: ZaakCreateKoppeling) {
    return koppeling.zaak.initiatorIdentificatie
      ? "zaak.aanmaken.initiator.overgenomen"
      : "zaak.aanmaken.initiator.geen";
  }

  private toRestZaakAanmaakKoppeling(
    koppeling: ZaakCreateKoppeling | null,
  ): GeneratedType<"RestZaakAanmaakKoppeling"> | null {
    if (!koppeling) return null;

    return {
      zaakUuid: koppeling.zaak.uuid,
      relatieType: koppeling.relatieType,
    };
  }

  private async copyInitiator(
    initiator?: GeneratedType<"BetrokkeneIdentificatie"> | null,
  ) {
    this.copiedInitiator.set(
      initiator
        ? { ...initiator, naam: await this.readInitiatorNaam(initiator) }
        : null,
    );
    this.applyCopiedInitiator();
  }

  private async readInitiatorNaam(
    initiator: GeneratedType<"BetrokkeneIdentificatie">,
  ) {
    const identification =
      initiator.bsn ?? initiator.vestigingsnummer ?? initiator.kvkNummer;
    try {
      const betrokkene =
        initiator.type === "BSN" && initiator.temporaryPersonId
          ? await this.queryClient.query({
              ...this.klantenService.readPersoon(
                initiator.temporaryPersonId,
                this.koppeling()?.zaak.zaaktype.uuid,
              ),
              staleTime: "static",
            })
          : await this.queryClient.query({
              ...this.klantenService.readBedrijf(
                new BetrokkeneIdentificatie(initiator),
              ),
              staleTime: "static",
            });
      return betrokkene.naam ?? identification;
    } catch {
      return identification;
    }
  }

  private applyCopiedInitiator() {
    const initiator = this.copiedInitiator();
    const zaaktypeSettings = this.zaaktypeSettings();
    const isAllowed =
      !initiator ||
      !zaaktypeSettings ||
      initiatorAllowedByZaaktype(initiator, zaaktypeSettings);

    this.initiatorNotCopied.set(!isAllowed);
    this.form.controls.initiatorIdentificatie.setValue(
      isAllowed ? initiator : null,
    );
    this.form.controls.initiatorIdentificatie.disable();
  }

  async initiatorSelected(user: GeneratedType<"RestPersoon" | "RestBedrijf">) {
    if (!user.identificatieType) {
      this.utilService.openSnackbarError(
        "msg.error.bedrijf.geen.identificatie",
      );
      return;
    }

    this.form.controls.initiatorIdentificatie.setValue({
      ...user,
      type: user.identificatieType,
    });
    await this.actionsSidenav().close();
  }

  private applyZaaktypeSettings(
    zaaktypeSettings: GeneratedType<"RestZaaktypeAanmaakInstellingen">,
  ) {
    this.form.controls.groep.enable();
    this.appliedZaaktypeSettings.set(zaaktypeSettings);

    this.form.controls.vertrouwelijkheidaanduiding.setValue(
      this.confidentialityNotices.find(
        ({ value }) => value === zaaktypeSettings.vertrouwelijkheidaanduiding,
      ),
    );

    this.applyInitiatorSettings();
  }

  private applyInitiatorSettings() {
    if (this.koppeling()) {
      this.applyCopiedInitiator();
      return;
    }

    if (!this.canAddInitiator()) {
      this.form.controls.initiatorIdentificatie.setValue(null);
      this.form.controls.initiatorIdentificatie.disable();
      return;
    }

    this.form.controls.initiatorIdentificatie.enable();
  }

  protected async openSideNav(action: string) {
    this.activeSideAction.set(action);
    await this.actionsSidenav().open();
  }

  private async handleProductRequest(
    productRequest?: GeneratedType<"RestInboxProductaanvraag">,
  ) {
    if (!productRequest?.initiatorID) return;

    this.form.controls.toelichting.setValue(
      `Vanuit productaanvraag van type ${productRequest.type}`,
    );

    const { initiatorID } = productRequest;
    switch (initiatorID.length) {
      case BSN_LENGTH: {
        const result = await this.queryClient.query({
          ...this.klantenService.readPersoon(initiatorID),
          staleTime: "static",
        });
        if (!result.identificatieType) return;
        this.form.controls.initiatorIdentificatie.setValue({
          ...result,
          type: result.identificatieType,
        });
        break;
      }
      case VESTIGINGSNUMMER_LENGTH: {
        const result = await this.queryClient.query({
          ...this.klantenService.readBedrijf(
            new BetrokkeneIdentificatie({
              vestigingsnummer: initiatorID,
              identificatieType: "VN",
            }),
          ),
          staleTime: "static",
        });
        if (!result.identificatieType) return;
        this.form.controls.initiatorIdentificatie.setValue({
          ...result,
          type: result.identificatieType,
        });
        break;
      }
    }
  }

  protected bagDisplayValue(bagObjects: GeneratedType<"RestBagObject">[]) {
    const value = bagObjects
      .map(({ omschrijving }) => omschrijving)
      .join(" | ");

    if (value.length <= 100) return value;

    return this.translateService.instant(
      "msg.aantal.bag-objecten.geselecteerd",
      {
        aantal: bagObjects.length,
      },
    );
  }

  // This is required for the `zac-bag-zoek` to work as expected
  protected bagObjectSelected() {}

  clearInitiator() {
    this.form.controls.initiatorIdentificatie.setValue(null);
  }

  clearBagObjecten() {
    this.form.controls.bagObjecten.setValue([]);
  }
}
