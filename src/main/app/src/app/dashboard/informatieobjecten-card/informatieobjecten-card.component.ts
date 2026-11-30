/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, effect, inject } from "@angular/core";
import { MatIconAnchor } from "@angular/material/button";
import { MatIcon } from "@angular/material/icon";
import { MatPaginator } from "@angular/material/paginator";
import { MatProgressSpinner } from "@angular/material/progress-spinner";
import { MatSort, MatSortHeader } from "@angular/material/sort";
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
import { SignaleringenService } from "../../signaleringen.service";
import { DashboardCardComponent } from "../dashboard-card/dashboard-card.component";

@Component({
  selector: "zac-informatieobjecten-card",
  templateUrl: "./informatieobjecten-card.component.html",
  styleUrls: [
    "../dashboard-card/dashboard-card.component.less",
    "./informatieobjecten-card.component.less",
  ],
  standalone: true,
  imports: [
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
})
export class InformatieobjectenCardComponent extends DashboardCardComponent<
  GeneratedType<"RestEnkelvoudigInformatieobject">
> {
  private readonly signaleringenService = inject(SignaleringenService);

  columns = [
    "titel",
    "registratiedatumTijd",
    "informatieobjectTypeOmschrijving",
    "auteur",
    "url",
  ] as const;

  parameters = computed(() => ({
    signaleringType: this.data().signaleringType,
  }));

  ioQuery = injectQuery(() => ({
    ...this.signaleringenService.listInformatieobjectenSignalering(
      this.parameters().signaleringType!,
    ),
    enabled: this.parameters().signaleringType !== undefined,
    staleTime: this.staleWhenReadEarlier(StaleTimes.Long),
  }));

  constructor() {
    super();

    effect(() => {
      this.dataSource.data = this.ioQuery.data() ?? [];
    });
  }

  protected onLoad(): void {
    if (!this.data().signaleringType) this.dataSource.data = [];
  }
}
