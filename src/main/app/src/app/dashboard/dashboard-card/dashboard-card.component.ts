/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  AfterViewInit,
  Component,
  inject,
  input,
  OnInit,
  viewChild,
} from "@angular/core";
import { MatPaginator } from "@angular/material/paginator";
import { MatSort } from "@angular/material/sort";
import { MatTableDataSource } from "@angular/material/table";
import { IdentityService } from "../../identity/identity.service";
import { StaleTimes } from "../../shared/http/zac-query-client";
import { GeneratedType } from "../../shared/utils/generated-types";
import { DashboardCard } from "../model/dashboard-card";

@Component({
  template: "",
  styleUrls: ["./dashboard-card.component.less"],
  standalone: true,
})
export abstract class DashboardCardComponent<
    T extends
      GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject"> = GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject">,
    C extends readonly string[] = readonly string[],
    D extends DashboardCard = DashboardCard,
  >
  implements OnInit, AfterViewInit
{
  protected readonly identityService = inject(IdentityService);

  readonly data = input.required<D>();

  readonly paginator = viewChild(MatPaginator);
  readonly sort = viewChild(MatSort);
  dataSource: MatTableDataSource<T> = new MatTableDataSource<T>();

  abstract readonly columns: C;

  // Cards that fetch one page at a time and expose totaal via a template
  // binding must opt out, otherwise MatTableDataSource overwrites
  // paginator.length with the current page size (data.length).
  protected serverSidePagination = false;

  private readSince = Date.now();

  /**
   * Shows what is cached at once, but reads it again when it was read before
   * this visit of the dashboard, or before `forgetEarlierReads()`.
   */
  protected staleWhenReadEarlier(staleTime: number) {
    return (query: { state: { dataUpdatedAt: number } }) =>
      query.state.dataUpdatedAt <= this.readSince
        ? StaleTimes.Instant
        : staleTime;
  }

  protected forgetEarlierReads() {
    this.readSince = Date.now();
  }

  ngOnInit(): void {
    this.onLoad();
  }

  ngAfterViewInit(): void {
    if (!this.serverSidePagination) {
      const paginator = this.paginator();
      if (paginator) this.dataSource.paginator = paginator;
      const sort = this.sort();
      if (sort) this.dataSource.sort = sort;
    }
  }

  protected onLoad(): void {}
}
