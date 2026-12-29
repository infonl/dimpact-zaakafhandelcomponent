/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  inject,
  input,
  linkedSignal,
} from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatCardModule } from "@angular/material/card";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import { MatPaginatorModule, PageEvent } from "@angular/material/paginator";
import { MatSelectModule } from "@angular/material/select";
import { MatSlideToggleModule } from "@angular/material/slide-toggle";
import { MatSortModule, Sort } from "@angular/material/sort";
import { MatTableModule } from "@angular/material/table";
import { RouterLink } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";
import { injectQuery } from "@tanstack/angular-query-experimental";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { injectLastSuccessfulSearch } from "../../shared/http/last-successful-search";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { SortDirectionPipe } from "../../shared/pipes/sort-direction.pipe";
import { DateRangeFilterComponent } from "../../shared/table-zoek-filters/date-range-filter/date-range-filter.component";
import { FacetFilterComponent } from "../../shared/table-zoek-filters/facet-filter/facet-filter.component";
import { TekstFilterComponent } from "../../shared/table-zoek-filters/tekst-filter/tekst-filter.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { toSorteerRichting } from "../../shared/utils/sort-direction";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";
import { BetrokkeneIdentificatie } from "../../zaken/model/betrokkeneIdentificatie";
import {
  getDefaultZoekParameters,
  hasActiveSearchFilters,
  ZoekParameters,
} from "../../zoeken/model/zoek-parameters";
import { ZoekenService } from "../../zoeken/zoeken.service";
import { KlantenService } from "../klanten.service";

type KlantZakenZoekopdracht = {
  zoekParameters: ZoekParameters;
  /** The roltype the klant must have in the zaak; `null` for any. */
  betrokkenheid: string | null;
  betrokkeneIdentificatie: string;
};

@Component({
  selector: "zac-klant-zaken-tabel",
  imports: [
    SortDirectionPipe,
    ZaakIdentificatieComponent,
    MatCardModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatSortModule,
    MatPaginatorModule,
    MatSlideToggleModule,
    MatFormFieldModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    RouterLink,
    TranslatePipe,
    DatumPipe,
    EmptyPipe,
    TekstFilterComponent,
    FacetFilterComponent,
    DateRangeFilterComponent,
  ],
  standalone: true,
  templateUrl: "./klant-zaken-tabel.component.html",
  styleUrl: "./klant-zaken-tabel.component.less",
})
export class KlantZakenTabelComponent {
  private readonly zoekenService = inject(ZoekenService);
  private readonly klantenService = inject(KlantenService);

  readonly klant =
    input.required<GeneratedType<"RestBedrijf" | "RestPersoon">>();

  protected readonly columns = [
    "identificatie",
    "betrokkene",
    "status",
    "groep",
    "behandelaar",
    "startdatum",
    "zaaktype",
    "omschrijving",
    "url",
  ] as const;
  protected readonly filterColumns = this.columns.map((n) => n + "_filter");

  protected readonly distinctRoltypenQuery = injectQuery(() => ({
    ...this.klantenService.listRoltypen(),
    select: (roltypen) => [...new Set(roltypen.map(({ naam }) => naam))],
  }));

  private readonly requestedZoekopdracht = linkedSignal<
    string,
    KlantZakenZoekopdracht
  >({
    source: () =>
      this.getBetrokkeneIdentificatie(
        new BetrokkeneIdentificatie(this.klant()),
      ),
    computation: (betrokkeneIdentificatie, previous) => {
      if (!previous) {
        return {
          zoekParameters: {
            ...getDefaultZoekParameters(),
            type: "ZAAK",
            rows: 10,
            alleenOpenstaandeZaken: true,
          },
          betrokkenheid: null,
          betrokkeneIdentificatie,
        };
      }
      return {
        ...previous.value,
        zoekParameters: { ...previous.value.zoekParameters, page: 0 },
        betrokkeneIdentificatie,
      };
    },
  });

  protected readonly search = injectLastSuccessfulSearch({
    requested: this.requestedZoekopdracht,
    query: (zoekopdracht) =>
      this.zoekenService.list(this.toZoekParameters(zoekopdracht)),
  });

  protected readonly zoekParameters = computed(
    () => this.search.requested().zoekParameters,
  );
  protected readonly betrokkenheid = computed(
    () => this.search.requested().betrokkenheid,
  );
  protected readonly actieveFilters = computed(() =>
    hasActiveSearchFilters(this.toZoekParameters(this.search.requested())),
  );
  protected readonly zoekResultaat = computed(() => {
    const zoekResultaat = this.search.data();
    return {
      resultaten: (zoekResultaat?.resultaten ??
        []) as GeneratedType<"RestZaakZoekObject">[],
      totaal: zoekResultaat?.totaal ?? 0,
      filters: zoekResultaat?.filters ?? {},
    };
  });

  private toZoekParameters({
    zoekParameters,
    betrokkenheid,
    betrokkeneIdentificatie,
  }: KlantZakenZoekopdracht): ZoekParameters {
    return {
      ...zoekParameters,
      zoeken: {
        ...zoekParameters.zoeken,
        [this.setBetrokkeneFieldToSolrKeyName(betrokkenheid)]:
          betrokkeneIdentificatie,
      },
    };
  }

  private getBetrokkeneIdentificatie(betrokkene: BetrokkeneIdentificatie) {
    if (betrokkene.bsn) return `P-${betrokkene.bsn}`;
    if (betrokkene.vestigingsnummer && betrokkene.kvkNummer)
      return `V-${betrokkene.kvkNummer}-${betrokkene.vestigingsnummer}`;
    if (betrokkene.kvkNummer) return `K-${betrokkene.kvkNummer}`;
    return "";
  }

  protected getBetrokkenheid(zaak: GeneratedType<"RestZaakZoekObject">) {
    const betrokkene = new BetrokkeneIdentificatie(this.klant());

    return Object.entries(zaak.betrokkenen ?? {}).reduce<string[]>(
      (acc, [rol, identifiers]) => {
        const identifierList = identifiers;
        if (betrokkene.bsn && identifierList.includes(`P-${betrokkene.bsn}`)) {
          acc.push(this.makeSolrKeyNameReadableBetrokkeneType(rol));
        }

        if (
          betrokkene.vestigingsnummer &&
          betrokkene.kvkNummer &&
          identifierList.includes(
            `V-${betrokkene.kvkNummer}-${betrokkene.vestigingsnummer}`,
          )
        ) {
          acc.push(this.makeSolrKeyNameReadableBetrokkeneType(rol));
        } else if (
          betrokkene.kvkNummer &&
          identifierList.includes(`K-${betrokkene.kvkNummer}`)
        ) {
          acc.push(this.makeSolrKeyNameReadableBetrokkeneType(rol));
        }
        return acc;
      },
      [],
    );
  }

  private setBetrokkeneFieldToSolrKeyName(betrokkene: string | null): string {
    return betrokkene
      ? "zaak_betrokkene_" + betrokkene.replace(/ /g, "_")
      : "ZAAK_BETROKKENEN";
  }

  private makeSolrKeyNameReadableBetrokkeneType(fieldName: string): string {
    return fieldName.replace(/_/g, " ");
  }

  protected filterChanged(
    veld: string,
    filter: GeneratedType<"FilterParameters">,
  ) {
    const { filters } = this.zoekParameters();
    this.searchFirstPage({ filters: { ...filters, [veld]: filter } });
  }

  protected zoekenChanged(veld: string, waarde: string) {
    const { zoeken } = this.zoekParameters();
    this.searchFirstPage({ zoeken: { ...zoeken, [veld]: waarde } });
  }

  protected datumChanged(
    veld: string,
    range: GeneratedType<"RestDateRange"> | null | undefined,
  ) {
    const { datums } = this.zoekParameters();
    this.searchFirstPage({
      datums: { ...datums, [veld]: range ?? { from: null, through: null } },
    });
  }

  protected afgerondeZakenChanged(inclusiefAfgerondeZaken: boolean) {
    this.searchFirstPage({ alleenOpenstaandeZaken: !inclusiefAfgerondeZaken });
  }

  protected betrokkenheidChanged(betrokkenheid?: string | null) {
    this.searchFirstPage({}, betrokkenheid ?? null);
  }

  protected sortChanged({ active, direction }: Sort) {
    this.searchFirstPage({
      sorteerVeld: active as GeneratedType<"SorteerVeld">,
      sorteerRichting: toSorteerRichting(direction),
    });
  }

  protected pageChanged({ pageIndex, pageSize }: PageEvent) {
    const zoekopdracht = this.search.requested();
    this.search.request({
      ...zoekopdracht,
      zoekParameters: {
        ...zoekopdracht.zoekParameters,
        page: pageIndex,
        rows: pageSize,
      },
    });
  }

  protected clearFilters() {
    this.searchFirstPage(
      {
        zoeken: {},
        filters: {},
        datums: {},
        sorteerVeld: undefined,
        sorteerRichting: null,
      },
      null,
    );
  }

  private searchFirstPage(
    changes: Partial<ZoekParameters>,
    betrokkenheid = this.betrokkenheid(),
  ) {
    const zoekopdracht = this.search.requested();
    this.search.request({
      ...zoekopdracht,
      zoekParameters: { ...zoekopdracht.zoekParameters, ...changes, page: 0 },
      betrokkenheid,
    });
  }
}
