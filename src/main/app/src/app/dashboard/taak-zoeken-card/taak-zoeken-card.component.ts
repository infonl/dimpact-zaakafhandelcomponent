/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  signal,
  untracked,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { MatIconAnchor } from "@angular/material/button";
import { MatIcon } from "@angular/material/icon";
import { MatPaginator } from "@angular/material/paginator";
import { MatProgressBar } from "@angular/material/progress-bar";
import { MatProgressSpinner } from "@angular/material/progress-spinner";
import { MatSort, MatSortHeader, Sort } from "@angular/material/sort";
import {
  MatCell,
  MatCellDef,
  MatColumnDef,
  MatHeaderCell,
  MatHeaderCellDef,
  MatHeaderRow,
  MatHeaderRowDef,
  MatNoDataRow,
  MatRow,
  MatRowDef,
  MatTable,
} from "@angular/material/table";
import { RouterLink } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";
import { hashKey } from "@tanstack/angular-query-experimental";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { injectLastSuccessfulSearch } from "../../shared/http/last-successful-search";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { SortDirectionPipe } from "../../shared/pipes/sort-direction.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { toSorteerRichting } from "../../shared/utils/sort-direction";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";
import { TakenMijnDatasource } from "../../taken/taken-mijn/taken-mijn-datasource";
import {
  getDefaultZoekParameters,
  ZoekParameters,
} from "../../zoeken/model/zoek-parameters";
import { ZoekenService } from "../../zoeken/zoeken.service";
import { DashboardCardComponent } from "../dashboard-card/dashboard-card.component";

@Component({
  selector: "zac-taak-zoeken-card",
  imports: [
    SortDirectionPipe,
    ZaakIdentificatieComponent,
    MatTable,
    MatSort,
    MatColumnDef,
    MatHeaderCellDef,
    MatHeaderCell,
    MatSortHeader,
    MatCellDef,
    TypedMatCellDefDirective,
    MatCell,
    MatHeaderRowDef,
    MatHeaderRow,
    MatRowDef,
    MatRow,
    MatNoDataRow,
    MatPaginator,
    MatProgressBar,
    MatProgressSpinner,
    MatIconAnchor,
    MatIcon,
    RouterLink,
    TranslatePipe,
    DatumPipe,
    EmptyPipe,
  ],
  standalone: true,
  templateUrl: "./taak-zoeken-card.component.html",
  styleUrls: [
    "../dashboard-card/dashboard-card.component.less",
    "./taak-zoeken-card.component.less",
  ],
})
export class TaakZoekenCardComponent extends DashboardCardComponent<
  GeneratedType<"RestTaakZoekObject">
> {
  private readonly zoekenService = inject(ZoekenService);

  private readonly destroyRef = inject(DestroyRef);

  columns = [
    "naam",
    "creatiedatum",
    "zaakIdentificatie",
    "zaaktypeOmschrijving",
    "url",
  ] as const;
  protected override serverSidePagination = true;
  pageSize = 5;

  private readonly requestedZoekParameters = signal<ZoekParameters>({
    ...TakenMijnDatasource.mijnLopendeTaken(getDefaultZoekParameters()),
    sorteerVeld: "TAAK_CREATIEDATUM",
    sorteerRichting: "DESC",
    rows: this.pageSize,
    page: 0,
  });

  protected readonly search = injectLastSuccessfulSearch({
    requested: this.requestedZoekParameters,
    query: (zoekParameters) => this.zoekenService.list(zoekParameters),
  });

  protected readonly zoekParameters = this.search.requested;
  protected readonly totaal = computed(() => this.search.data()?.totaal ?? 0);

  protected readonly isLoadingAnotherPage = computed(
    () =>
      this.search.query.isFetching() &&
      this.search.shown() !== undefined &&
      hashKey([this.search.requested()]) !== hashKey([this.search.params()]),
  );

  constructor() {
    super();

    effect(() => {
      const resultaten = this.search.data()?.resultaten ?? [];
      untracked(() => {
        this.dataSource.data = resultaten as typeof this.dataSource.data;
      });
    });
  }

  override ngAfterViewInit(): void {
    super.ngAfterViewInit();
    const sort = this.sort();
    if (!sort) return;

    sort.sortChange
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ active, direction }: Sort) => {
        this.search.request({
          ...this.zoekParameters(),
          sorteerVeld: active as GeneratedType<"SorteerVeld">,
          sorteerRichting: toSorteerRichting(direction),
          page: 0,
        });
      });
  }

  onPageChange({ pageIndex }: { pageIndex: number }) {
    this.search.request({ ...this.zoekParameters(), page: pageIndex });
  }

  protected override onLoad(): void {
    this.search.request(this.zoekParameters());
  }
}
