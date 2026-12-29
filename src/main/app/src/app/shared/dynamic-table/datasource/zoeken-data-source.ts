/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { DataSource } from "@angular/cdk/collections";
import { CdkDragDrop, moveItemInArray } from "@angular/cdk/drag-drop";
import { EventEmitter, effect, signal, untracked } from "@angular/core";
import { MatPaginator } from "@angular/material/paginator";
import { MatSort } from "@angular/material/sort";
import { BehaviorSubject, Observable, Subscription, merge } from "rxjs";
import { tap } from "rxjs/operators";
import {
  ZoekParameters,
  getDefaultZoekParameters,
} from "../../../zoeken/model/zoek-parameters";
import { ZoekenService } from "../../../zoeken/zoeken.service";
import { injectLastSuccessfulSearch } from "../../http/last-successful-search";
import {
  SessionStorageUtil,
  WerklijstZoekParameter,
} from "../../storage/session-storage.util";
import { GeneratedType } from "../../utils/generated-types";
import { toSortDirection, toSorteerRichting } from "../../utils/sort-direction";
import { ColumnPickerValue } from "../column-picker/column-picker-value";
import { ZoekenColumn } from "../model/zoeken-column";

export abstract class ZoekenDataSource<
  OBJECT extends
    GeneratedType<"AbstractRestZoekObjectExtendsAbstractRestZoekObject">,
> extends DataSource<OBJECT> {
  // Signals behind the fields the werklijst templates read, so an OnPush view shows each search result.
  private readonly zoekParametersState = signal<ZoekParameters>(
    getDefaultZoekParameters(),
  );
  private readonly beschikbareFiltersState = signal<
    Partial<
      Record<GeneratedType<"FilterVeld">, GeneratedType<"FilterResultaat">[]>
    >
  >({});
  private readonly totalItemsState = signal(0);
  private readonly rows = signal<OBJECT[]>([]);

  get zoekParameters() {
    return this.zoekParametersState();
  }

  set zoekParameters(zoekParameters: ZoekParameters) {
    this.zoekParametersState.set(zoekParameters);
  }

  get beschikbareFilters() {
    return this.beschikbareFiltersState();
  }

  set beschikbareFilters(
    beschikbareFilters: Partial<
      Record<GeneratedType<"FilterVeld">, GeneratedType<"FilterResultaat">[]>
    >,
  ) {
    this.beschikbareFiltersState.set(beschikbareFilters);
  }

  get totalItems() {
    return this.totalItemsState();
  }

  set totalItems(totalItems: number) {
    this.totalItemsState.set(totalItems);
  }

  paginator!: MatPaginator;
  sort!: MatSort;

  filtersChanged$ = new EventEmitter<void>();

  private tableSubject = new BehaviorSubject<OBJECT[]>([]);
  private _defaultColumns = new Map<ZoekenColumn, ColumnPickerValue>();
  private _columns = new Map<ZoekenColumn, ColumnPickerValue>();
  private _sessionKey = "";
  private _visibleColumns: ZoekenColumn[] = [];
  private _filterColumns: string[] = [];
  private _detailExpandColumns: ZoekenColumn[] = [];
  private _drop = false;
  private subscriptions$: Subscription[] = [];

  /** `null` until the table asks for its first search. */
  private readonly requestedZoekParameters = signal<ZoekParameters | null>(
    null,
  );

  private readonly search = injectLastSuccessfulSearch({
    requested: this.requestedZoekParameters,
    query: (zoekParameters) => ({
      ...this.zoekenService.list(zoekParameters ?? getDefaultZoekParameters()),
      enabled: zoekParameters !== null,
    }),
    onRevert: (zoekParameters) => {
      if (zoekParameters) this.revert(zoekParameters);
    },
  });

  /**
   * Built with `new` from the constructor of a werklijst component, so that it
   * runs in the injection context of that component.
   */
  protected constructor(
    public readonly werklijst: GeneratedType<"Werklijst">,
    private readonly zoekenService: ZoekenService,
  ) {
    super();
    this.zoekParameters = {
      ...getDefaultZoekParameters(),
      ...SessionStorageUtil.getItem(
        `${werklijst}_LIJSTPARAMETERS` satisfies WerklijstZoekParameter,
        getDefaultZoekParameters(),
      ),
    };

    effect(() => {
      const zoekResultaat = this.search.data();
      if (!zoekResultaat) return;
      untracked(() => this.setData(zoekResultaat));
    });
  }

  protected abstract initZoekparameters(
    zoekParameters: ZoekParameters,
  ): ZoekParameters;

  private updateZoekParameters() {
    this.zoekParameters = this.initZoekparameters(this.zoekParameters);
    this.zoekParameters.page = this.paginator.pageIndex;
    this.zoekParameters.rows = this.paginator.pageSize;
    this.zoekParameters.sorteerRichting = toSorteerRichting(
      this.sort.direction,
    );
    this.zoekParameters.sorteerVeld = this.sort.active
      ? (this.sort.active as GeneratedType<"SorteerVeld">)
      : undefined;

    return SessionStorageUtil.setItem(
      `${this.werklijst}_LIJSTPARAMETERS` satisfies WerklijstZoekParameter,
      this.zoekParameters,
    );
  }

  connect(): Observable<OBJECT[] | readonly OBJECT[]> {
    this.subscriptions$.push(
      this.sort.sortChange.subscribe(() => (this.paginator.pageIndex = 0)),
    );
    this.subscriptions$.push(
      merge(this.sort.sortChange, this.paginator.page)
        .pipe(tap(() => this.load()))
        .subscribe(),
    );
    return this.tableSubject.asObservable();
  }

  /**
   *  Called when the table is being destroyed. Use this function, to clean up
   * any open connections or free any held resources that were set up during connect.
   */
  disconnect() {
    this.subscriptions$.forEach((s) => {
      s.unsubscribe();
    });
    this.tableSubject.complete();
  }

  /**
   * Searches with the current `zoekParameters`. When they have not changed, the cached rows stay: the `ZOEKINDEX`
   * screen event reads them again once the search index shows a change, also one of a bulk action.
   */
  load() {
    setTimeout(() => {
      const zoekParameters = this.updateZoekParameters();
      this.search.request(
        JSON.parse(JSON.stringify(zoekParameters)) as ZoekParameters,
      );
    });
  }

  private revert(zoekParameters: ZoekParameters) {
    this.zoekParameters = SessionStorageUtil.setItem(
      `${this.werklijst}_LIJSTPARAMETERS` satisfies WerklijstZoekParameter,
      zoekParameters,
    );
    this.paginator.pageIndex = zoekParameters.page;
  }

  clear() {
    this.totalItems = 0;
    this.showRows([]);
  }

  private showRows(rows: OBJECT[]) {
    this.rows.set(rows);
    this.tableSubject.next(rows);
  }

  replaceRow(id: string, changes: Partial<OBJECT>) {
    const previous = this.data.find((row) => row.id === id);
    if (!previous) return null;

    const current = { ...previous, ...changes };
    this.showRows(this.data.map((row) => (row === previous ? current : row)));
    return { previous, current };
  }

  drop(event: CdkDragDrop<string[]>) {
    this._drop = true;
    setTimeout(() => (this._drop = false), 1000);
    const extraIndex = this.visibleColumns.includes(ZoekenColumn.SELECT)
      ? 1
      : 0;
    moveItemInArray(
      this.visibleColumns,
      event.previousIndex + extraIndex,
      event.currentIndex + extraIndex,
    );
    moveItemInArray(
      this.filterColumns,
      event.previousIndex + extraIndex,
      event.currentIndex + extraIndex,
    );
  }

  private setData(
    response: GeneratedType<"RestZoekResultaatExtendsAbstractRestZoekObject">,
  ) {
    this.totalItems = response.totaal ?? 0;
    this.showRows((response.resultaten ?? []) as OBJECT[]);
    this.beschikbareFilters = response.filters ?? {};
  }

  setViewChilds(paginator: MatPaginator, sort: MatSort) {
    this.paginator = paginator;
    this.sort = sort;
    this.load();
  }

  /**
   * Columns can only be instantiated with the initColumns method
   *
   * @param defaultColumns available columns
   */
  initColumns(defaultColumns: Map<ZoekenColumn, ColumnPickerValue>) {
    const key = this.werklijst + "Columns";
    const sessionColumnsString = SessionStorageUtil.getItem<string>(key, "");
    const sessionColumns: Map<ZoekenColumn, ColumnPickerValue> | undefined =
      sessionColumnsString !== ""
        ? new Map(
            JSON.parse(sessionColumnsString) as [
              ZoekenColumn,
              ColumnPickerValue,
            ][],
          )
        : undefined;
    // sometimes we remove / add columns based on the logged in user / policies.
    // to support switching between users within the same session, the default columns must be leading.
    // we only map the ColumnPickerValues from session storage for columns that are in the default column list.
    const mergedEntries = [...defaultColumns.entries()].map(
      ([k, v]) => [k, sessionColumns?.get(k) || v] as const,
    );
    const columns = new Map(mergedEntries);
    this._defaultColumns = defaultColumns;
    this._columns = columns;
    this._sessionKey = key;
    this.updateColumns(columns);
  }

  resetColumns() {
    this._columns = new Map(this._defaultColumns);
    this.updateColumns(this._defaultColumns);
  }

  /**
   * Update column visibility
   *
   * @param columns updated columns
   */
  updateColumns(columns: Map<ZoekenColumn, ColumnPickerValue>) {
    this._visibleColumns = [...columns.keys()].filter(
      (key) => columns.get(key) !== ColumnPickerValue.HIDDEN,
    );
    this._detailExpandColumns = [...columns.keys()].filter(
      (key) => columns.get(key) === ColumnPickerValue.HIDDEN,
    );
    this._filterColumns = this.visibleColumns.map((c) => c + "_filter");
    this.storeColumns(columns);
  }

  reset() {
    this.zoekParameters = SessionStorageUtil.setItem(
      `${this.werklijst}_LIJSTPARAMETERS` satisfies WerklijstZoekParameter,
      { ...getDefaultZoekParameters(), rows: this.paginator.pageSize },
    );
    this.sort.active = this.zoekParameters.sorteerVeld ?? "";
    this.sort.direction = toSortDirection(this.zoekParameters.sorteerRichting);
    this.paginator.pageIndex = 0;
    this.load();
  }

  filtersChanged() {
    this.paginator.pageIndex = 0;
    this.filtersChanged$.emit();
    this.load();
  }

  private storeColumns(columns: Map<string, ColumnPickerValue>) {
    const columnsString = JSON.stringify(Array.from(columns.entries()));
    SessionStorageUtil.setItem(this._sessionKey, columnsString);
  }

  /* column getters, NO setters!*/
  get columns() {
    return this._columns;
  }

  get visibleColumns() {
    return this._visibleColumns;
  }

  get detailExpandColumns() {
    return this._detailExpandColumns;
  }

  get filterColumns() {
    return this._filterColumns;
  }

  get data(): OBJECT[] {
    return this.rows();
  }

  zoekopdrachtChanged(
    actieveZoekopdracht: GeneratedType<"RestZoekopdracht"> | null,
  ) {
    if (!this._drop) {
      // view is reinitialized after a drop event, but the data doesn't change, so don't reload the data after a drop event.
      if (actieveZoekopdracht?.json) {
        this.zoekParameters = JSON.parse(
          actieveZoekopdracht.json,
        ) as ZoekParameters;
        if (this.zoekParameters.sorteerVeld)
          this.sort.active = this.zoekParameters.sorteerVeld;
        if (this.zoekParameters.sorteerRichting)
          this.sort.direction = toSortDirection(
            this.zoekParameters.sorteerRichting,
          );
        this.load();
      } else if (actieveZoekopdracht === null) {
        this.reset();
      } else {
        this.load();
      }
    }
  }

  zoekopdrachtResetToFirstPage() {
    this.zoekParameters.page = 0;

    SessionStorageUtil.setItem(
      `${this.werklijst}_LIJSTPARAMETERS` satisfies WerklijstZoekParameter,
      this.zoekParameters,
    );
  }
}
