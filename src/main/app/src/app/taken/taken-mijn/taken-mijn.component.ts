/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { SlicePipe } from "@angular/common";
import {
  AfterViewInit,
  Component,
  inject,
  OnDestroy,
  OnInit,
  signal,
  viewChild,
} from "@angular/core";
import { SortDirectionPipe } from "../../shared/pipes/sort-direction.pipe";

import { DragDropModule } from "@angular/cdk/drag-drop";
import { MatIconAnchor, MatIconButton } from "@angular/material/button";
import { MatIcon } from "@angular/material/icon";
import { MatPaginator } from "@angular/material/paginator";
import { MatSort, MatSortModule } from "@angular/material/sort";
import { MatTable, MatTableModule } from "@angular/material/table";
import { ActivatedRoute, RouterLink } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";
import { ColumnPickerValue } from "../../shared/dynamic-table/column-picker/column-picker-value";
import { ColumnPickerComponent } from "../../shared/dynamic-table/column-picker/column-picker.component";
import { TextIcon } from "../../shared/edit/text-icon";
import { DagenPipe } from "../../shared/pipes/dagen.pipe";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { DateRangeFilterComponent } from "../../shared/table-zoek-filters/date-range-filter/date-range-filter.component";
import { FacetFilterComponent } from "../../shared/table-zoek-filters/facet-filter/facet-filter.component";
import { TekstFilterComponent } from "../../shared/table-zoek-filters/tekst-filter/tekst-filter.component";
import { DateConditionals } from "../../shared/utils/date-conditionals";
import { ZoekenService } from "../../zoeken/zoeken.service";
import { TaakZoekObjectDetailsComponent } from "../taak-zoek-object-details/taak-zoek-object-details.component";

import { GebruikersvoorkeurenService } from "../../gebruikersvoorkeuren/gebruikersvoorkeuren.service";
import { ZoekopdrachtComponent } from "../../gebruikersvoorkeuren/zoekopdracht/zoekopdracht.component";
import { DetailExpandComponent } from "../../shared/detail-expand/detail-expand.component";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { WerklijstComponent } from "../../shared/dynamic-table/datasource/werklijst-component";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";
import { TakenMijnDatasource } from "./taken-mijn-datasource";

@Component({
  imports: [
    SortDirectionPipe,
    DetailExpandComponent,
    ZaakIdentificatieComponent,
    DragDropModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatSortModule,
    MatPaginator,
    MatIcon,
    MatIconButton,
    MatIconAnchor,
    RouterLink,
    TranslatePipe,
    SlicePipe,
    EmptyPipe,
    DatumPipe,
    DagenPipe,
    FacetFilterComponent,
    TekstFilterComponent,
    DateRangeFilterComponent,
    ZoekopdrachtComponent,
    ColumnPickerComponent,
    TaakZoekObjectDetailsComponent,
  ],
  standalone: true,
  templateUrl: "./taken-mijn.component.html",
  styleUrl: "./taken-mijn.component.less",
})
export class TakenMijnComponent
  extends WerklijstComponent
  implements AfterViewInit, OnInit, OnDestroy
{
  readonly route = inject(ActivatedRoute);
  private readonly zoekenService = inject(ZoekenService);
  readonly gebruikersvoorkeurenService = inject(GebruikersvoorkeurenService);

  dataSource: TakenMijnDatasource;
  readonly paginator = viewChild.required(MatPaginator);
  readonly sort = viewChild.required(MatSort);
  readonly table = viewChild.required(MatTable);
  readonly expandedRow = signal<GeneratedType<"RestTaakZoekObject"> | null>(
    null,
  );

  fataledatumIcon: TextIcon = new TextIcon(
    DateConditionals.provideFormControlValue(DateConditionals.isExceeded),
    "report_problem",
    "errorVerlopen_icon",
    "msg.datum.overschreden",
    "error",
  );

  constructor() {
    super();
    this.dataSource = new TakenMijnDatasource(this.zoekenService);
  }

  override ngOnInit(): void {
    super.ngOnInit();
    this.dataSource.initColumns(this.defaultColumns());
  }

  ngAfterViewInit(): void {
    this.dataSource.setViewChilds(this.paginator(), this.sort());
    this.table().dataSource = this.dataSource;
  }

  protected isAfterDate(datum: Date | string | null | undefined): boolean {
    return DateConditionals.isExceeded(datum ?? null);
  }

  defaultColumns(): Map<ZoekenColumn, ColumnPickerValue> {
    return new Map([
      [ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.ZAAK_IDENTIFICATIE, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.ZAAK_OMSCHRIJVING, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.ZAAK_TOELICHTING, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.ZAAKTYPE_OMSCHRIJVING, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.CREATIEDATUM, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.FATALEDATUM, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.DAGEN_TOT_FATALEDATUM, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.GROEP, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.TOELICHTING, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.URL, ColumnPickerValue.STICKY],
    ]);
  }

  resetColumns(): void {
    this.dataSource.resetColumns();
  }

  filtersChange(): void {
    this.dataSource.filtersChanged();
  }

  ngOnDestroy(): void {
    // Make sure when returning to this comnponent, the very first page is loaded
    this.dataSource.zoekopdrachtResetToFirstPage();
  }
}
