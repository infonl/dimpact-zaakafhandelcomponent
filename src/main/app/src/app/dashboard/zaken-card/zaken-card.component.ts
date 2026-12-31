/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  signal,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { MatIconAnchor } from "@angular/material/button";
import { MatIcon } from "@angular/material/icon";
import { MatPaginator } from "@angular/material/paginator";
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
import { injectQuery } from "@tanstack/angular-query-experimental";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { StaleTimes } from "../../shared/http/zac-query-client";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { toSorteerRichting } from "../../shared/utils/sort-direction";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";
import { SignaleringenService } from "../../signaleringen.service";
import { DashboardCardComponent } from "../dashboard-card/dashboard-card.component";
import { SignaleringDashboardCard } from "../model/dashboard-card";

const DEFAULT_SORT_FIELD: GeneratedType<"SorteerVeld"> = "SIGNALERING_TIJDSTIP";
const DEFAULT_SORT_ORDER: GeneratedType<"SorteerRichting"> = "DESC";
const SORTABLE_FIELDS = [
  "ZAAK_IDENTIFICATIE",
  "ZAAK_STARTDATUM",
  "ZAAK_ZAAKTYPE",
  "ZAAK_OMSCHRIJVING",
] as const satisfies GeneratedType<"SorteerVeld">[];

@Component({
  selector: "zac-zaken-card",
  imports: [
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
    MatProgressSpinner,
    MatIconAnchor,
    MatIcon,
    RouterLink,
    TranslatePipe,
    DatumPipe,
    EmptyPipe,
  ],
  standalone: true,
  templateUrl: "./zaken-card.component.html",
  styleUrls: [
    "../dashboard-card/dashboard-card.component.less",
    "./zaken-card.component.less",
  ],
})
export class ZakenCardComponent extends DashboardCardComponent<
  GeneratedType<"RestZaakOverzicht">,
  SignaleringDashboardCard
> {
  private readonly signaleringenService = inject(SignaleringenService);

  private readonly destroyRef = inject(DestroyRef);

  columns = [
    "identificatie",
    "startdatum",
    "zaaktype",
    "omschrijving",
    "url",
  ] as const;
  protected override serverSidePagination = true;
  pageSize = 5;
  readonly pageNumber = signal(0);
  readonly sortField = signal<GeneratedType<"SorteerVeld">>(DEFAULT_SORT_FIELD);
  readonly sortOrder =
    signal<GeneratedType<"SorteerRichting">>(DEFAULT_SORT_ORDER);

  readonly parameters = computed(() => ({
    signaleringType: this.data().signaleringType,
    page: this.pageNumber(),
    pageSize: this.pageSize,
    sortField: this.sortField(),
    sortOrder: this.sortOrder(),
  }));

  zakenQuery = injectQuery(() => ({
    ...this.signaleringenService.listZakenSignalering(
      this.parameters().signaleringType,
      {
        page: this.parameters().page,
        rows: this.parameters().pageSize,
        sortField: this.parameters().sortField,
        sortOrder: this.parameters().sortOrder,
      },
    ),
    staleTime: this.staleWhenReadEarlier(StaleTimes.Short),
  }));

  constructor() {
    super();

    effect(() => {
      this.dataSource.data = this.zakenQuery.data()?.resultaten ?? [];
    });

    // Listing the signaleringen deletes the stale ones, so the total can drop below the page this card shows.
    // Asking for that page again is rejected by the backend, so move to the last page that still exists.
    // The cached pages are read again, because they were loaded before the stale signaleringen were deleted.
    effect(() => {
      const totaal = this.zakenQuery.data()?.totaal;
      if (
        totaal === null ||
        totaal === undefined ||
        this.zakenQuery.isFetching()
      )
        return;
      const lastPageNumber = Math.max(0, Math.ceil(totaal / this.pageSize) - 1);
      if (this.pageNumber() > lastPageNumber) {
        this.forgetEarlierReads();
        this.pageNumber.set(lastPageNumber);
      }
    });
  }

  override ngAfterViewInit(): void {
    super.ngAfterViewInit();
    const sort = this.sort();
    if (!sort) return;

    sort.sortChange
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ active, direction }: Sort) => {
        this.pageNumber.set(0);
        const sortField = SORTABLE_FIELDS.find((field) => field === active);
        const sortOrder = toSorteerRichting(direction);
        if (sortOrder && sortField) {
          this.sortField.set(sortField);
          this.sortOrder.set(sortOrder);
        } else {
          this.sortField.set(DEFAULT_SORT_FIELD);
          this.sortOrder.set(DEFAULT_SORT_ORDER);
        }
      });
  }

  onPageChange({ pageIndex }: { pageIndex: number }) {
    this.pageNumber.set(pageIndex);
  }
}
