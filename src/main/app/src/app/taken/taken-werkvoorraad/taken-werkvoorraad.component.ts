/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { SelectionModel } from "@angular/cdk/collections";
import { CdkDrag, CdkDropList } from "@angular/cdk/drag-drop";
import { ComponentType } from "@angular/cdk/portal";
import { SlicePipe } from "@angular/common";
import {
  AfterViewInit,
  Component,
  computed,
  inject,
  OnDestroy,
  OnInit,
  signal,
  viewChild,
} from "@angular/core";
import { toSignal } from "@angular/core/rxjs-interop";
import { MatBadge } from "@angular/material/badge";
import {
  MatButton,
  MatIconAnchor,
  MatIconButton,
} from "@angular/material/button";
import { MatCheckbox } from "@angular/material/checkbox";
import { MatDialog } from "@angular/material/dialog";
import { MatIcon } from "@angular/material/icon";
import {
  MatPaginator,
  MatPaginatorModule,
  PageEvent,
} from "@angular/material/paginator";
import { MatSort, MatSortModule } from "@angular/material/sort";
import { MatTable, MatTableModule } from "@angular/material/table";
import { ActivatedRoute, RouterLink } from "@angular/router";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import {
  injectMutation,
  injectMutationState,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { map } from "rxjs";
import { BatchProcessService } from "src/app/shared/batch-progress/batch-process.service";
import { UtilService } from "../../core/service/util.service";
import { GebruikersvoorkeurenService } from "../../gebruikersvoorkeuren/gebruikersvoorkeuren.service";
import { ZoekopdrachtComponent } from "../../gebruikersvoorkeuren/zoekopdracht/zoekopdracht.component";
import { IdentityService } from "../../identity/identity.service";
import { DetailExpandComponent } from "../../shared/detail-expand/detail-expand.component";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { ColumnPickerValue } from "../../shared/dynamic-table/column-picker/column-picker-value";
import { ColumnPickerComponent } from "../../shared/dynamic-table/column-picker/column-picker.component";
import { WerklijstComponent } from "../../shared/dynamic-table/datasource/werklijst-component";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { TextIcon } from "../../shared/edit/text-icon";
import { PatchBody } from "../../shared/http/http-client";
import { DagenPipe } from "../../shared/pipes/dagen.pipe";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { SortDirectionPipe } from "../../shared/pipes/sort-direction.pipe";
import { DateRangeFilterComponent } from "../../shared/table-zoek-filters/date-range-filter/date-range-filter.component";
import { FacetFilterComponent } from "../../shared/table-zoek-filters/facet-filter/facet-filter.component";
import { TekstFilterComponent } from "../../shared/table-zoek-filters/tekst-filter/tekst-filter.component";
import { DateConditionals } from "../../shared/utils/date-conditionals";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";
import { ZoekenService } from "../../zoeken/zoeken.service";
import { TaakZoekObjectDetailsComponent } from "../taak-zoek-object-details/taak-zoek-object-details.component";
import { TakenVerdelenDialogComponent } from "../taken-verdelen-dialog/taken-verdelen-dialog.component";
import { TakenVrijgevenDialogComponent } from "../taken-vrijgeven-dialog/taken-vrijgeven-dialog.component";
import { TakenService } from "../taken.service";
import { TakenWerkvoorraadDatasource } from "./taken-werkvoorraad-datasource";

@Component({
  imports: [
    SortDirectionPipe,
    DetailExpandComponent,
    ZaakIdentificatieComponent,
    CdkDrag,
    CdkDropList,
    DagenPipe,
    DateRangeFilterComponent,
    DatumPipe,
    EmptyPipe,
    FacetFilterComponent,
    MatBadge,
    MatButton,
    MatCheckbox,
    MatIcon,
    MatIconAnchor,
    MatIconButton,
    MatPaginatorModule,
    MatSortModule,
    MatTableModule,
    TypedMatCellDefDirective,
    RouterLink,
    SlicePipe,
    TaakZoekObjectDetailsComponent,
    TekstFilterComponent,
    TranslatePipe,
    ZoekopdrachtComponent,
    ColumnPickerComponent,
  ],
  standalone: true,
  templateUrl: "./taken-werkvoorraad.component.html",
  styleUrl: "./taken-werkvoorraad.component.less",
})
export class TakenWerkvoorraadComponent
  extends WerklijstComponent
  implements AfterViewInit, OnInit, OnDestroy
{
  override readonly route = inject(ActivatedRoute);
  private readonly takenService = inject(TakenService);
  protected readonly utilService = inject(UtilService);
  private readonly identityService = inject(IdentityService);
  private readonly dialog = inject(MatDialog);
  private readonly zoekenService = inject(ZoekenService);
  override readonly gebruikersvoorkeurenService = inject(
    GebruikersvoorkeurenService,
  );
  private readonly translateService = inject(TranslateService);
  private readonly batchProcessService = inject(BatchProcessService);

  protected readonly selection = new SelectionModel<
    GeneratedType<"RestTaakZoekObject">
  >(true, []);
  private readonly selectedTaken = toSignal(
    this.selection.changed.pipe(map(({ source }) => source.selected)),
    { initialValue: [] },
  );
  protected readonly isSelected = computed(
    () => this.selectedTaken().length > 0,
  );
  protected dataSource: TakenWerkvoorraadDatasource;
  private readonly paginator = viewChild.required(MatPaginator);
  private readonly sort = viewChild.required(MatSort);
  private readonly table = viewChild.required(MatTable);
  protected readonly expandedRow =
    signal<GeneratedType<"RestTaakZoekObject"> | null>(null);

  protected fataledatumIcon = new TextIcon(
    DateConditionals.provideFormControlValue(DateConditionals.isExceeded),
    "report_problem",
    "warningVerlopen_icon",
    "msg.datum.overschreden",
    "error",
  );

  protected readonly takenLoading = signal(false);
  private toekenning?: {
    groep?: GeneratedType<"RestGroup">;
    medewerker?: GeneratedType<"RestUser">;
  };

  private readonly loggedInUserQuery = injectQuery(() =>
    this.identityService.readLoggedInUser(),
  );
  protected readonly assignToMeMutation = injectMutation(() => ({
    ...this.takenService.toekennenAanIngelogdeMedewerkerVanuitLijst(),
    onSuccess: ({ behandelaar }, { taakId }) => {
      if (!behandelaar) return;

      this.updateRow(taakId, {
        behandelaarNaam: behandelaar.naam,
        behandelaarGebruikersnaam: behandelaar.username,
      });
    },
  }));

  constructor() {
    super();
    this.dataSource = new TakenWerkvoorraadDatasource(this.zoekenService);
  }

  override ngOnInit() {
    super.ngOnInit();
    this.dataSource.initColumns(this.defaultColumns());
  }

  ngAfterViewInit() {
    this.dataSource.setViewChilds(this.paginator(), this.sort());
    this.table().dataSource = this.dataSource;
  }

  protected showAssignToMe(
    taakZoekObject: GeneratedType<"RestTaakZoekObject">,
  ) {
    if (!taakZoekObject.rechten.canToekennen) return false;
    const loggedInUser = this.loggedInUserQuery.data();
    if (!loggedInUser) return false;
    if (loggedInUser.username === taakZoekObject.behandelaarGebruikersnaam)
      return false;
    if (!taakZoekObject.groepID) return false;
    return loggedInUser.groupIds?.includes(taakZoekObject.groepID) ?? false;
  }

  private readonly pendingAssignments = injectMutationState(() => ({
    filters: {
      mutationKey:
        this.takenService.toekennenAanIngelogdeMedewerkerVanuitLijst()
          .mutationKey,
      status: "pending",
    },
    select: (mutation) =>
      (mutation.state.variables as PatchBody<"/rest/taken/lijst/toekennen/mij">)
        .taakId,
  }));

  protected readonly pendingTaakIds = computed(
    () => new Set(this.pendingAssignments()),
  );

  protected assignToMe(
    taakZoekObject: GeneratedType<"RestTaakZoekObject">,
    event: MouseEvent,
  ) {
    event.stopPropagation();
    if (!taakZoekObject.groepID) return;
    this.assignToMeMutation.mutate({
      taakId: taakZoekObject.id,
      zaakUuid: taakZoekObject.zaakUuid,
      groepId: taakZoekObject.groepID,
    });
  }

  protected isAllSelected(): boolean {
    const numSelected = this.selectedTaken().length;
    const numRows = this.dataSource.data.length;
    return numSelected === numRows;
  }

  protected masterToggle() {
    if (this.isAllSelected()) {
      this.selection.clear();
      return;
    }
    this.selection.select(...this.dataSource.data);
  }

  protected checkboxLabel(row?: GeneratedType<"RestTaakZoekObject">): string {
    if (!row) {
      return `actie.alles.${
        this.isAllSelected() ? "deselecteren" : "selecteren"
      }`;
    }

    return `actie.${this.isRowSelected(row) ? "deselecteren" : "selecteren"}`;
  }

  protected isRowSelected(row: GeneratedType<"RestTaakZoekObject">) {
    return this.selectedTaken().includes(row);
  }

  protected countSelected(checkIfTaskHasHandler = false): number {
    return this.selectedTaken().filter(
      ({ behandelaarGebruikersnaam }) =>
        !checkIfTaskHasHandler || !!behandelaarGebruikersnaam,
    ).length;
  }

  protected openVerdelenScherm() {
    this.handleAssignOrReleaseWorkflow(TakenVerdelenDialogComponent);
  }

  protected openVrijgevenScherm() {
    this.handleAssignOrReleaseWorkflow(TakenVrijgevenDialogComponent, true);
  }

  protected isAfterDate(datum: Date | string | null | undefined) {
    return DateConditionals.isExceeded(datum ?? null);
  }

  protected defaultColumns(): Map<ZoekenColumn, ColumnPickerValue> {
    const columns = new Map([
      [ZoekenColumn.SELECT, ColumnPickerValue.STICKY],
      [ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.ZAAK_IDENTIFICATIE, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.ZAAK_OMSCHRIJVING, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.ZAAK_TOELICHTING, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.ZAAKTYPE_OMSCHRIJVING, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.CREATIEDATUM, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.FATALEDATUM, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.DAGEN_TOT_FATALEDATUM, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.GROEP, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.BEHANDELAAR, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.TOELICHTING, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.URL, ColumnPickerValue.STICKY],
    ]);
    if (!this.werklijstRechten()?.canZakenTakenVerdelen) {
      columns.delete(ZoekenColumn.SELECT);
    }
    return columns;
  }

  protected override paginatorChanged($event: PageEvent) {
    super.paginatorChanged($event);
    this.selection.clear();
  }

  protected resetColumns() {
    this.dataSource.resetColumns();
  }

  protected filtersChange() {
    this.selection.clear();
    this.dataSource.filtersChanged();
  }

  private updateRow(
    id: string,
    changes: Partial<GeneratedType<"RestTaakZoekObject">>,
  ) {
    const replacedRow = this.dataSource.replaceRow(id, changes);
    if (!replacedRow) return;

    const { previous, current } = replacedRow;
    if (this.expandedRow() === previous) this.expandedRow.set(current);
    if (this.selection.isSelected(previous)) {
      this.selection.deselect(previous);
      this.selection.select(current);
    }
  }

  private handleAssignOrReleaseWorkflow<T>(
    dialogComponent: ComponentType<T>,
    release = false,
  ) {
    const screenEventResourceId = crypto.randomUUID();
    const tasks = this.selection.selected.filter(
      ({ behandelaarGebruikersnaam }) =>
        !release || !!behandelaarGebruikersnaam,
    );
    let skippedTakenCount = 0;

    this.batchProcessService.subscribe({
      ids: tasks.map(({ id }) => id),
      progressSubscription: {
        opcode: "ANY",
        objectType: "TAAK",
        onNotification: (id, event) => {
          if (event.opcode === "SKIPPED") skippedTakenCount++;
          if (event.opcode !== "UPDATED") return;

          const { groep, medewerker } = this.toekenning ?? {};
          this.updateRow(id, {
            ...(groep && { groepID: groep.id, groepNaam: groep.naam }),
            behandelaarGebruikersnaam: medewerker?.username,
            behandelaarNaam: medewerker?.naam,
          });
        },
      },
      finalSubscription: {
        objectType: "ANY",
        opcode: "UPDATED",
        screenEventResourceId,
      },
      finally: () => {
        this.selection.clear();
        this.takenLoading.set(false);
        this.batchProcessService.stop();
        this.showSkippedTakenMessage(skippedTakenCount);
      },
    });

    this.dialog
      .open(dialogComponent, {
        data: {
          taken: tasks,
          screenEventResourceId,
        },
      })
      .beforeClosed()
      .subscribe((result: typeof this.toekenning | boolean) => {
        this.toekenning = typeof result === "object" ? result : undefined;
        if (!result) {
          this.batchProcessService.stop();
          return;
        }

        const message =
          tasks.length === 1
            ? this.translateService.instant(
                release ? "msg.vrijgegeven.taak" : "msg.verdeeld.taak",
              )
            : this.translateService.instant(
                release ? "msg.vrijgegeven.taken" : "msg.verdeeld.taken",
                {
                  aantal: tasks.length,
                },
              );
        this.batchProcessService.showProgress(message, {
          onTimeout: () => {
            this.utilService.openSnackbar("msg.error.timeout");
          },
        });
      });
  }

  ngOnDestroy() {
    // Make sure when returning to this component, the very first page is loaded
    this.dataSource.zoekopdrachtResetToFirstPage();
  }

  private showSkippedTakenMessage(aantal: number) {
    if (!aantal) return;
    this.utilService.openSnackbar(
      `msg.taken.verdelen.overgeslagen.${aantal === 1 ? "enkelvoud" : "meervoud"}`,
      { aantal },
      8,
    );
  }
}
