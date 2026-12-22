/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TitleCasePipe } from "@angular/common";
import {
  booleanAttribute,
  Component,
  computed,
  inject,
  input,
  OnDestroy,
  OnInit,
  output,
  signal,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatExpansionPanelActionRow } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { MatSidenav } from "@angular/material/sidenav";
import { MatSortModule } from "@angular/material/sort";
import { MatTableModule } from "@angular/material/table";
import { Router } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";
import { injectQuery } from "@tanstack/angular-query-experimental";
import { Subject, takeUntil } from "rxjs";
import { TypedMatCellDefDirective } from "../../../shared/directives/typed-mat-cell-def.directive";
import { trackControl } from "../../../shared/form/control-state";
import { ZacInput } from "../../../shared/form/input/input";
import { ZacSelect } from "../../../shared/form/select/select";
import { PutBody } from "../../../shared/http/http-client";
import { EmptyPipe } from "../../../shared/pipes/empty.pipe";
import {
  BSN_LENGTH,
  KVK_LENGTH,
  POSTAL_CODE_LENGTH,
  VESTIGINGSNUMMER_LENGTH,
} from "../../../shared/utils/constants";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { toI18nKey } from "../../../shared/utils/i18n-key";
import { CustomValidators } from "../../../shared/validators/customValidators";
import { buildBedrijfRouteLink } from "../../bedrijf-route-link";
import { KlantenService } from "../../klanten.service";
import { FormCommunicatieService } from "../form-communicatie-service";

@Component({
  selector: "zac-bedrijf-zoek",
  imports: [
    ZacSelect,
    EmptyPipe,
    ZacInput,
    ReactiveFormsModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatSortModule,
    MatButtonModule,
    MatIconModule,
    MatExpansionPanelActionRow,
    TranslatePipe,
    TitleCasePipe,
  ],
  standalone: true,
  templateUrl: "./bedrijf-zoek.component.html",
  styleUrl: "./bedrijf-zoek.component.less",
})
export class BedrijfZoekComponent implements OnInit, OnDestroy {
  private readonly klantenService = inject(KlantenService);
  private readonly formCommunicationService = inject(FormCommunicatieService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly router = inject(Router);

  readonly bedrijf = output<GeneratedType<"RestBedrijf">>();
  readonly isSelectable = input(false, { transform: booleanAttribute });
  readonly sideNav = input<MatSidenav>();
  readonly syncEnabled = input(false);

  readonly blockSearch = input<boolean>(false);

  private readonly searchCriteria = signal<
    PutBody<"/rest/klanten/bedrijven"> | undefined
  >(undefined);
  private readonly bedrijvenQuery = injectQuery(() => ({
    ...this.klantenService.listBedrijven(this.searchCriteria()!),
    enabled: this.searchCriteria() !== undefined,
  }));
  private readonly searchResult = computed(() =>
    this.searchCriteria() === undefined
      ? undefined
      : this.bedrijvenQuery.data(),
  );
  readonly bedrijven = computed(() => this.searchResult()?.resultaten ?? []);
  readonly foutmelding = computed(
    () => this.searchResult()?.foutmelding ?? undefined,
  );
  bedrijfColumns = [
    "naam",
    "kvk",
    "vestigingsnummer",
    "type",
    "adres",
    "acties",
  ] as const;
  readonly loading = computed(() => this.bedrijvenQuery.isFetching());
  types = [
    "HOOFDVESTIGING",
    "NEVENVESTIGING",
    "RECHTSPERSOON",
  ] satisfies GeneratedType<"BedrijfType">[];
  protected readonly typeLabel = toI18nKey;
  uuid = crypto.randomUUID();
  private readonly destroy$ = new Subject<void>();

  public readonly formGroup = this.formBuilder.group({
    kvkNummer: this.formBuilder.control<number | null>(null, [
      Validators.minLength(KVK_LENGTH),
      Validators.maxLength(KVK_LENGTH),
    ]),
    naam: this.formBuilder.control<string | null>(null, [
      CustomValidators.bedrijfsnaam,
      Validators.maxLength(100),
    ]),
    vestigingsnummer: this.formBuilder.control<string | null>(null, [
      Validators.minLength(VESTIGINGSNUMMER_LENGTH),
      Validators.maxLength(VESTIGINGSNUMMER_LENGTH),
    ]),
    rsin: this.formBuilder.control<string | null>(null, [
      Validators.minLength(BSN_LENGTH),
      Validators.maxLength(BSN_LENGTH),
    ]),
    postcode: this.formBuilder.control<string | null>(null, [
      CustomValidators.postcode,
      Validators.maxLength(POSTAL_CODE_LENGTH),
    ]),
    huisnummer: this.formBuilder.control<number | null>(null, [
      Validators.min(1),
      Validators.max(99999),
      Validators.maxLength(5),
    ]),
    plaats: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(50),
    ]),
    type: this.formBuilder.control<GeneratedType<"BedrijfType"> | null>(null),
  });
  private readonly readForm = trackControl(signal(this.formGroup));
  private readonly formHasValues = this.readForm(({ controls }) =>
    [
      controls.kvkNummer,
      controls.naam,
      controls.vestigingsnummer,
      controls.rsin,
      controls.postcode,
      controls.huisnummer,
      controls.plaats,
      controls.type,
    ].some((control) => control.enabled && Boolean(control.value)),
  );
  private readonly formValid = this.readForm((form) => form.valid);
  readonly isValid = computed(
    () => !!this.formHasValues() && !!this.formValid() && !this.blockSearch(),
  );

  constructor() {
    this.formGroup.controls.type.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((type) => {
        const rsinRequired = type === "RECHTSPERSOON";
        if (rsinRequired) {
          this.formGroup.controls.rsin.addValidators(Validators.required);
        } else {
          this.formGroup.controls.rsin.removeValidators(Validators.required);
        }
      });

    this.formGroup.controls.postcode.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((postcode) => {
        if (postcode) {
          this.formGroup.controls.huisnummer.addValidators(Validators.required);
        } else {
          this.formGroup.controls.huisnummer.removeValidators(
            Validators.required,
          );
        }
      });

    this.formGroup.controls.huisnummer.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((huisnummer) => {
        if (huisnummer) {
          this.formGroup.controls.postcode.addValidators(Validators.required);
        } else {
          this.formGroup.controls.postcode.removeValidators(
            Validators.required,
          );
        }
      });
  }

  ngOnInit() {
    if (!this.syncEnabled()) return;

    this.formCommunicationService.itemSelected$
      .pipe(takeUntil(this.destroy$))
      .subscribe(({ selected, uuid }) => {
        if (selected && uuid !== this.uuid) {
          this.wissen();
        }
      });
  }

  zoekBedrijven() {
    const data = this.formGroup.value;
    this.searchCriteria.set({
      ...data,
      kvkNummer: data.kvkNummer ? String(data.kvkNummer) : null,
    });
  }

  openBedrijfPagina(bedrijf: GeneratedType<"RestBedrijf">) {
    void this.sideNav()?.close();
    const link = buildBedrijfRouteLink(bedrijf);
    if (link) {
      void this.router.navigate(link);
    }
  }

  selectBedrijf(bedrijf: GeneratedType<"RestBedrijf">) {
    this.bedrijf.emit(bedrijf);
    this.wissen();

    if (!this.syncEnabled()) return;
    this.formCommunicationService.notifyItemSelected(this.uuid);
  }

  wissen() {
    this.formGroup.reset();
    this.searchCriteria.set(undefined);
  }

  ngOnDestroy() {
    this.destroy$.next();
    this.destroy$.complete();
  }
}
