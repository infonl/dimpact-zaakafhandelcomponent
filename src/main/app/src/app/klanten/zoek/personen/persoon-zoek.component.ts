/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  booleanAttribute,
  Component,
  computed,
  DoCheck,
  effect,
  inject,
  input,
  OnDestroy,
  OnInit,
  output,
  signal,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  Validators,
} from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatExpansionPanelActionRow } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { MatSidenav } from "@angular/material/sidenav";
import { MatSortModule } from "@angular/material/sort";
import { MatTableModule } from "@angular/material/table";
import { Router } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";
import { injectQuery, QueryClient } from "@tanstack/angular-query-experimental";
import { Subject, takeUntil } from "rxjs";
import { ConfiguratieService } from "../../../configuratie/configuratie.service";
import { PickedDate, toApiDate } from "../../../date-time";
import { TypedMatCellDefDirective } from "../../../shared/directives/typed-mat-cell-def.directive";
import { trackControl } from "../../../shared/form/control-state";
import { ZacDate } from "../../../shared/form/date/date";
import { ZacInput } from "../../../shared/form/input/input";
import { ZacSelect } from "../../../shared/form/select/select";
import { PutBody } from "../../../shared/http/http-client";
import { DatumPipe } from "../../../shared/pipes/datum.pipe";
import { EmptyPipe } from "../../../shared/pipes/empty.pipe";
import {
  BSN_LENGTH,
  POSTAL_CODE_LENGTH,
} from "../../../shared/utils/constants";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { CustomValidators } from "../../../shared/validators/customValidators";
import { KlantenService } from "../../klanten.service";
import { FormCommunicatieService } from "../form-communicatie-service";

@Component({
  selector: "zac-persoon-zoek",
  imports: [
    ZacSelect,
    ZacInput,
    ZacDate,
    ReactiveFormsModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatSortModule,
    MatButtonModule,
    MatIconModule,
    MatExpansionPanelActionRow,
    TranslatePipe,
    EmptyPipe,
    DatumPipe,
  ],
  standalone: true,
  templateUrl: "./persoon-zoek.component.html",
  styleUrl: "./persoon-zoek.component.less",
})
export class PersoonZoekComponent implements OnInit, DoCheck, OnDestroy {
  private readonly klantenService = inject(KlantenService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly configuratieService = inject(ConfiguratieService);
  private readonly formCommunicationService = inject(FormCommunicatieService);

  private readonly queryClient = inject(QueryClient);

  readonly persoon = output<GeneratedType<"RestPersoon">>();
  readonly isSelectable = input(false, { transform: booleanAttribute });
  readonly zaaktypeUUID = input<string | null | undefined>(null);
  readonly sideNav = input<MatSidenav>();
  readonly syncEnabled = input(false);

  readonly blockSearch = input<boolean>(false);

  private readonly destroy$ = new Subject<void>();

  private readonly personenParametersQuery = injectQuery(() =>
    this.klantenService.getPersonenParameters(),
  );
  private readonly queries = computed(
    () => this.personenParametersQuery.data() ?? [],
  );
  persoonColumns = [
    "bsn",
    "naam",
    "geboortedatum",
    "verblijfplaats",
    "acties",
  ] as const;
  private readonly searchCriteria = signal<
    | { body: PutBody<"/rest/klanten/personen">; zaaktypeUuid: string }
    | undefined
  >(undefined);
  private readonly personenQuery = injectQuery(() => {
    const criteria = this.searchCriteria();
    return {
      ...this.klantenService.listPersonen(
        criteria?.body ?? {},
        criteria?.zaaktypeUuid,
      ),
      enabled: criteria !== undefined,
    };
  });
  private readonly searchResult = computed(() =>
    this.searchCriteria() === undefined ? undefined : this.personenQuery.data(),
  );
  readonly personen = computed(() => this.searchResult()?.resultaten ?? []);
  readonly foutmelding = computed(() => this.searchResult()?.foutmelding);
  readonly loading = computed(() => this.personenQuery.isFetching());
  uuid = crypto.randomUUID();

  public formGroup = this.formBuilder.group({
    bsn: this.formBuilder.control<string | null>(null, [
      CustomValidators.bsn,
      Validators.maxLength(BSN_LENGTH),
    ]),
    geboortedatum: this.formBuilder.control<PickedDate | null>(null),
    voornamen: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(50),
    ]),
    voorvoegsel: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(10),
    ]),
    geslachtsnaam: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(50),
    ]),
    gemeenteVanInschrijving: this.formBuilder.control<
      string | null | { code: string }
    >(null, [Validators.min(1), Validators.max(9999), Validators.maxLength(4)]),
    straat: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(55),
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
  });
  private readonly readForm = trackControl(signal(this.formGroup));
  private readonly formValidForSearch = this.readForm(
    (form) =>
      form.valid &&
      this.getValidQueries(
        {
          ...form.value,
          geboortedatum: toApiDate(form.value.geboortedatum),
        },
        true,
      ).length > 0,
  );
  readonly isValid = computed(
    () => !!this.formValidForSearch() && !this.blockSearch(),
  );
  protected readonly gemeenteVanInschrijvingDisabled = this.readForm(
    (form) => form.controls.gemeenteVanInschrijving.disabled,
  );

  private readonly brpGemeentenQuery = injectQuery(() =>
    this.klantenService.listAuthorisedBrpGemeenten(),
  );
  protected readonly brpGemeenten = computed(
    () => this.brpGemeentenQuery.data() ?? [],
  );

  constructor() {
    this.formGroup.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((value) => {
        const parameters = {
          ...value,
          geboortedatum: toApiDate(value.geboortedatum),
        };
        this.updateControls(this.getValidQueries(parameters, false));
      });

    effect(() => {
      const gemeenten = this.brpGemeenten();
      const [gemeente] = gemeenten;
      if (gemeente && gemeenten.length === 1) {
        this.formGroup.controls.gemeenteVanInschrijving.setValue(gemeente);
      }
    });
  }

  ngOnInit() {
    if (!this.syncEnabled()) return;

    this.uuid = crypto.randomUUID();

    this.formCommunicationService.itemSelected$
      .pipe(takeUntil(this.destroy$))
      .subscribe(({ selected, uuid }) => {
        if (!selected) return;
        if (uuid === this.uuid) return;
        this.clearFormAndData();
      });
  }

  ngDoCheck() {
    this.readForm.check();
  }

  private getValidQueries(
    parameters: Partial<
      Record<keyof GeneratedType<"RestListPersonenParameters">, unknown>
    >,
    compleet: boolean,
  ) {
    return Object.keys(this.formGroup.controls).reduce((acc, key) => {
      if (parameters[key as keyof typeof parameters]) {
        // Verwijder alle queries die met dit gevulde veld niet kunnen
        return this.getQueriesWithoutCardinality(
          acc,
          key as keyof GeneratedType<"RestPersonenParameters">,
          "NON",
        );
      } else if (compleet) {
        // Verwijder alles queries die zonder dit lege veld niet kunnen
        return this.getQueriesWithoutCardinality(
          acc,
          key as keyof typeof parameters,
          "REQ",
        );
      }
      return acc;
    }, this.queries());
  }

  private getQueriesWithoutCardinality(
    queries: GeneratedType<"RestPersonenParameters">[],
    key: keyof GeneratedType<"RestPersonenParameters">,
    cardinality: GeneratedType<"Cardinaliteit">,
  ) {
    return queries.filter((query) => query[key] !== cardinality);
  }

  private getQueriesWithCardinality(
    queries: GeneratedType<"RestPersonenParameters">[],
    key: keyof GeneratedType<"RestPersonenParameters">,
    cardinality: GeneratedType<"Cardinaliteit">,
  ) {
    return queries.filter((query) => query[key] === cardinality);
  }

  private allQueriesHaveCardinality(
    queries: GeneratedType<"RestPersonenParameters">[],
    key: keyof GeneratedType<"RestPersonenParameters">,
    cardinality: GeneratedType<"Cardinaliteit">,
  ) {
    return (
      this.getQueriesWithCardinality(queries, key, cardinality).length ===
      queries.length
    );
  }

  protected setGemeenteVanInschrijvingToCurrentGemeente() {
    this.queryClient
      .query(this.configuratieService.readGemeenteCode())
      .then((gemeenteCode) => {
        this.formGroup.controls.gemeenteVanInschrijving.setValue(gemeenteCode);
      })
      .catch(() => undefined);
  }

  private updateControls(potential: GeneratedType<"RestPersonenParameters">[]) {
    const hasValues = potential.some(Boolean);
    for (const [key, control] of Object.entries(this.formGroup.controls)) {
      if (!hasValues) {
        this.enableField(control, true);
      } else if (
        this.allQueriesHaveCardinality(
          potential,
          key as keyof GeneratedType<"RestPersonenParameters">,
          "NON",
        )
      ) {
        this.requireField(control, false);
        this.enableField(control, false);
      } else {
        this.requireField(
          control,
          this.allQueriesHaveCardinality(
            potential,
            key as keyof GeneratedType<"RestPersonenParameters">,
            "REQ",
          ),
        );
        this.enableField(control, true);
      }
    }
    this.formGroup.updateValueAndValidity({ emitEvent: false });
  }

  private requireField(control: AbstractControl, required: boolean) {
    if (required) {
      control.addValidators(Validators.required);
    } else {
      control.removeValidators(Validators.required);
    }
  }

  private enableField(control: AbstractControl, enabled: boolean) {
    if (enabled) {
      control.enable({ emitEvent: false });
    } else {
      control.disable({ emitEvent: false });
      control.setValue(null, { emitEvent: false });
    }
  }

  zoekPersonen() {
    const { value } = this.formGroup;
    this.searchCriteria.set({
      body: {
        ...value,
        geboortedatum: toApiDate(value.geboortedatum),
        gemeenteVanInschrijving:
          typeof value.gemeenteVanInschrijving === "string"
            ? value.gemeenteVanInschrijving
            : value.gemeenteVanInschrijving?.code,
      },
      zaaktypeUuid: this.zaaktypeUUID() ?? "",
    });
  }

  protected selectPersoon(persoon: GeneratedType<"RestPersoon">) {
    this.persoon.emit(persoon);
    this.clearFormAndData();

    if (this.syncEnabled()) {
      this.formCommunicationService.notifyItemSelected(this.uuid);
    }
  }

  protected openPersoonPagina(persoon: GeneratedType<"RestPersoon">) {
    void this.sideNav()?.close();
    void this.router.navigate(["/persoon/", persoon.temporaryPersonId]);
  }

  protected clearFormAndData() {
    this.formGroup.reset();
    this.searchCriteria.set(undefined);
  }

  ngOnDestroy() {
    this.destroy$.next();
    this.destroy$.complete();
  }
}
