/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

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
import { map } from "rxjs";
import { SortDirectionPipe } from "../../shared/pipes/sort-direction.pipe";

import { SelectionModel } from "@angular/cdk/collections";
import { CdkDrag, CdkDropList } from "@angular/cdk/drag-drop";
import { ComponentType } from "@angular/cdk/portal";
import { SlicePipe } from "@angular/common";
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
import { RouterLink } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";
import { UtilService } from "../../core/service/util.service";
import { IdentityService } from "../../identity/identity.service";
import { ColumnPickerValue } from "../../shared/dynamic-table/column-picker/column-picker-value";
import { ColumnPickerComponent } from "../../shared/dynamic-table/column-picker/column-picker.component";
import { WerklijstComponent } from "../../shared/dynamic-table/datasource/werklijst-component";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { TextIcon } from "../../shared/edit/text-icon";
import { IndicatiesLayout } from "../../shared/indicaties/indicaties.component";
import { ZaakIndicatiesComponent } from "../../shared/indicaties/zaak-indicaties/zaak-indicaties.component";
import { DagenPipe } from "../../shared/pipes/dagen.pipe";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { DateRangeFilterComponent } from "../../shared/table-zoek-filters/date-range-filter/date-range-filter.component";
import { FacetFilterComponent } from "../../shared/table-zoek-filters/facet-filter/facet-filter.component";
import { TekstFilterComponent } from "../../shared/table-zoek-filters/tekst-filter/tekst-filter.component";
import { DateConditionals } from "../../shared/utils/date-conditionals";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZoekenService } from "../../zoeken/zoeken.service";
import { ZaakZoekObjectDetailsComponent } from "../zaak-zoek-object-details/zaak-zoek-object-details.component";
import { ZakenService } from "../zaken.service";

import { ActivatedRoute } from "@angular/router";
import { TranslateService } from "@ngx-translate/core";
import {
  injectMutation,
  injectMutationState,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { BatchProcessService } from "src/app/shared/batch-progress/batch-process.service";
import { GebruikersvoorkeurenService } from "../../gebruikersvoorkeuren/gebruikersvoorkeuren.service";
import { ZoekopdrachtComponent } from "../../gebruikersvoorkeuren/zoekopdracht/zoekopdracht.component";
import { DetailExpandComponent } from "../../shared/detail-expand/detail-expand.component";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { PutBody } from "../../shared/http/http-client";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";
import { ZakenVerdelenDialogComponent } from "../zaken-verdelen-dialog/zaken-verdelen-dialog.component";
import { ZakenVrijgevenDialogComponent } from "../zaken-vrijgeven-dialog/zaken-vrijgeven-dialog.component";
import { ZakenWerkvoorraadDatasource } from "./zaken-werkvoorraad-datasource";

@Component({
  imports: [
    SortDirectionPipe,
    DetailExpandComponent,
    ZaakIdentificatieComponent,
    CdkDrag,
    CdkDropList,
    ColumnPickerComponent,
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
    ZaakZoekObjectDetailsComponent,
    TekstFilterComponent,
    TranslatePipe,
    VertrouwelijkaanduidingToTranslationKeyPipe,
    ZaakIndicatiesComponent,
    ZoekopdrachtComponent,
  ],
  standalone: true,
  templateUrl: "./zaken-werkvoorraad.component.html",
  styleUrl: "./zaken-werkvoorraad.component.less",
})
export class ZakenWerkvoorraadComponent
  extends WerklijstComponent
  implements AfterViewInit, OnInit, OnDestroy
{
  private readonly zakenService = inject(ZakenService);
  override readonly gebruikersvoorkeurenService = inject(
    GebruikersvoorkeurenService,
  );
  override readonly route = inject(ActivatedRoute);
  private readonly zoekenService = inject(ZoekenService);
  protected readonly utilService = inject(UtilService);
  private readonly dialog = inject(MatDialog);
  private readonly identityService = inject(IdentityService);
  private readonly translateService = inject(TranslateService);
  private readonly batchProcessService = inject(BatchProcessService);

  protected readonly indicatiesLayout = IndicatiesLayout;
  private readonly assignToMeMutation = injectMutation(() => ({
    ...this.zakenService.toekennenAanIngelogdeMedewerkerVanuitLijst(),
    onSuccess: ({ behandelaar }, { zaakUUID }) => {
      if (!behandelaar) return;

      this.updateRow(zaakUUID, {
        behandelaarNaam: behandelaar.naam,
        behandelaarGebruikersnaam: behandelaar.username,
      });
    },
  }));

  private readonly pendingAssignments = injectMutationState(() => ({
    filters: {
      mutationKey:
        this.zakenService.toekennenAanIngelogdeMedewerkerVanuitLijst()
          .mutationKey,
      status: "pending",
    },
    select: (mutation) =>
      (mutation.state.variables as PutBody<"/rest/zaken/lijst/toekennen/mij">)
        .zaakUUID,
  }));

  protected readonly pendingZaakIds = computed(
    () => new Set(this.pendingAssignments()),
  );
  protected readonly selection = new SelectionModel<
    GeneratedType<"RestZaakZoekObject">
  >(true, []);
  private readonly selectedZaken = toSignal(
    this.selection.changed.pipe(map(({ source }) => source.selected)),
    { initialValue: [] },
  );
  protected readonly isSelected = computed(
    () => this.selectedZaken().length > 0,
  );
  protected dataSource: ZakenWerkvoorraadDatasource;
  private readonly paginator = viewChild.required(MatPaginator);
  private readonly sort = viewChild.required(MatSort);
  private readonly table = viewChild.required(MatTable);
  protected readonly expandedRow =
    signal<GeneratedType<"RestZaakZoekObject"> | null>(null);

  protected einddatumGeplandIcon = new TextIcon(
    DateConditionals.provideFormControlValue(DateConditionals.isExceeded),
    "report_problem",
    "warningVerlopen_icon",
    "msg.datum.overschreden",
    "warning",
  );
  protected uiterlijkeEinddatumAfdoeningIcon = new TextIcon(
    DateConditionals.provideFormControlValue(DateConditionals.isExceeded),
    "report_problem",
    "errorVerlopen_icon",
    "msg.datum.overschreden",
    "error",
  );

  protected readonly zakenLoading = signal(false);
  private toekenning:
    | {
        groep?: GeneratedType<"RestGroup">;
        medewerker?: GeneratedType<"RestUser">;
      }
    | undefined;

  private readonly loggedInUserQuery = injectQuery(() =>
    this.identityService.readLoggedInUser(),
  );

  constructor() {
    super();
    this.dataSource = new ZakenWerkvoorraadDatasource(this.zoekenService);
  }

  override ngOnInit() {
    super.ngOnInit();
    this.dataSource.initColumns(this.defaultColumns());
  }

  protected defaultColumns(): Map<ZoekenColumn, ColumnPickerValue> {
    const columns = new Map([
      [ZoekenColumn.SELECT, ColumnPickerValue.STICKY],
      [ZoekenColumn.ZAAK_DOT_IDENTIFICATIE, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.STATUS, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.ZAAKTYPE, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.OMSCHRIJVING, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.GROEP, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.COMMUNICATIEKANAAL, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.VERTROUWELIJKHEIDAANDUIDING, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.STARTDATUM, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.REGISTRATIEDATUM, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.OPENSTAANDE_TAKEN, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.EINDDATUM_GEPLAND, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.DAGEN_TOT_STREEFDATUM, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.BEHANDELAAR, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.UITERLIJKE_EINDDATUM_AFDOENING, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.DAGEN_TOT_FATALEDATUM, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.TOELICHTING, ColumnPickerValue.HIDDEN],
      [ZoekenColumn.INDICATIES, ColumnPickerValue.VISIBLE],
      [ZoekenColumn.URL, ColumnPickerValue.STICKY],
    ]);
    if (!this.werklijstRechten()?.canZakenTakenVerdelen) {
      columns.delete(ZoekenColumn.SELECT);
    }
    return columns;
  }

  ngAfterViewInit() {
    this.dataSource.setViewChilds(this.paginator(), this.sort());
    this.table().dataSource = this.dataSource;
  }

  protected isAllSelected() {
    const numSelected = this.selectedZaken().length;
    const numRows = this.dataSource.data.length;
    return numSelected === numRows;
  }

  protected isRowSelected(row: GeneratedType<"RestZaakZoekObject">) {
    return this.selectedZaken().includes(row);
  }

  protected countSelected(checkIfZaakHasHandler = false): number {
    return this.selectedZaken().filter(
      ({ behandelaarGebruikersnaam }) =>
        !checkIfZaakHasHandler || !!behandelaarGebruikersnaam,
    ).length;
  }

  protected masterToggle() {
    if (this.isAllSelected()) {
      this.selection.clear();
      return;
    }

    this.selection.select(...this.dataSource.data);
  }

  protected checkboxLabel(row?: GeneratedType<"RestZaakZoekObject">): string {
    if (!row) {
      return `actie.alles.${
        this.isAllSelected() ? "deselecteren" : "selecteren"
      }`;
    }

    return `actie.${this.isRowSelected(row) ? "deselecteren" : "selecteren"}`;
  }

  protected override paginatorChanged($event: PageEvent) {
    super.paginatorChanged($event);
    this.selection.clear();
  }

  protected isAfterDate(datum: Date | string | null | undefined) {
    return DateConditionals.isExceeded(datum ?? null);
  }

  protected resetColumns() {
    this.dataSource.resetColumns();
  }

  protected filtersChange() {
    this.selection.clear();
    this.dataSource.filtersChanged();
  }

  protected assignToMe(
    zaakZoekObject: GeneratedType<"RestZaakZoekObject">,
    $event: Event,
  ) {
    $event.stopPropagation();
    if (!zaakZoekObject.groepId) return;
    this.assignToMeMutation.mutate({
      zaakUUID: zaakZoekObject.id,
      groepId: zaakZoekObject.groepId,
    });
  }

  protected showAssignToMe(
    zaakZoekObject: GeneratedType<"RestZaakZoekObject">,
  ) {
    if (!zaakZoekObject.rechten.canToekennen) return false;
    const loggedInUser = this.loggedInUserQuery.data();
    if (!loggedInUser) return false;
    if (loggedInUser.username === zaakZoekObject.behandelaarGebruikersnaam)
      return false;
    if (!zaakZoekObject.groepId) return false;
    return loggedInUser.groupIds?.includes(zaakZoekObject.groepId) ?? false;
  }

  protected openVerdelenScherm() {
    this.handleAssigmentOrReleaseWorkflow(ZakenVerdelenDialogComponent);
  }

  protected openVrijgevenScherm() {
    this.handleAssigmentOrReleaseWorkflow(ZakenVrijgevenDialogComponent, true);
  }

  private updateRow(
    id: string,
    changes: Partial<GeneratedType<"RestZaakZoekObject">>,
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

  private handleAssigmentOrReleaseWorkflow<T>(
    dialogComponent: ComponentType<T>,
    release = false,
  ) {
    const geautoriseerdeZaken = this.selection.selected.filter(
      ({ isZaakspecifiekGeautoriseerd }) => isZaakspecifiekGeautoriseerd,
    );
    const zaken = release
      ? this.selection.selected.filter(
          ({ isZaakspecifiekGeautoriseerd, behandelaarGebruikersnaam }) =>
            !isZaakspecifiekGeautoriseerd && !!behandelaarGebruikersnaam,
        )
      : this.selection.selected;

    if (!zaken.length) {
      this.showSkippedZakenMessage(geautoriseerdeZaken.length);
      return;
    }
    const screenEventResourceId = crypto.randomUUID();
    const objectType = release ? "ZAKEN_VRIJGEVEN" : "ZAKEN_VERDELEN";
    this.batchProcessService.subscribe({
      ids: zaken.map(({ id }) => id),
      progressSubscription: {
        opcode: "ANY",
        objectType,
        onNotification: (id, event) => {
          if (event.opcode !== "UPDATED") return;

          const { groep, medewerker } = this.toekenning ?? {};
          this.updateRow(id, {
            ...(groep && { groepId: groep.id, groepNaam: groep.naam }),
            behandelaarGebruikersnaam: medewerker?.username ?? "",
            behandelaarNaam: medewerker?.naam ?? "",
          });
        },
      },
      finalSubscription: {
        opcode: "UPDATED",
        objectType,
        screenEventResourceId,
        onNotification: (event) =>
          this.showFailedZakenMessage(
            Number(event.objectId.detail ?? 0),
            release,
          ),
      },
      // the list reads again on the ZOEKINDEX event, once Solr shows the changed zaken
      finally: () => {
        this.selection.clear();
        this.zakenLoading.set(false);
        this.batchProcessService.stop();
      },
    });

    this.dialog
      .open(dialogComponent, {
        data: { zaken, screenEventResourceId },
      })
      .beforeClosed()
      .subscribe((result: typeof this.toekenning | boolean) => {
        this.toekenning = typeof result === "object" ? result : undefined;
        if (!result) {
          this.batchProcessService.stop();
          return;
        }

        const skippedZaken = release ? geautoriseerdeZaken : [];
        const verwerkteZaken = zaken.filter(
          (zaak) => !skippedZaken.includes(zaak),
        );

        this.zakenLoading.set(true);
        const message =
          verwerkteZaken.length === 1
            ? this.translateService.instant(
                release ? "msg.vrijgegeven.zaak" : "msg.verdeeld.zaak",
              )
            : this.translateService.instant(
                release ? "msg.vrijgegeven.zaken" : "msg.verdeeld.zaken",
                {
                  aantal: verwerkteZaken.length,
                },
              );
        this.batchProcessService.showProgress(message, {
          onTimeout: () => {
            this.utilService.openSnackbar("msg.error.timeout");
          },
        });
        this.showSkippedZakenMessage(skippedZaken.length);
      });
  }

  private showFailedZakenMessage(aantal: number, release: boolean) {
    if (!aantal) return;
    this.utilService.openSnackbar(
      `msg.zaken.${release ? "vrijgeven" : "verdelen"}.mislukt.${
        aantal === 1 ? "enkelvoud" : "meervoud"
      }`,
      { aantal },
      8,
    );
  }

  private showSkippedZakenMessage(aantal: number) {
    if (!aantal) return;
    this.utilService.openSnackbar(
      `msg.zaken.vrijgeven.overgeslagen.zaakspecifiek-geautoriseerd.${
        aantal === 1 ? "enkelvoud" : "meervoud"
      }`,
      { aantal },
      8,
    );
  }

  ngOnDestroy() {
    // Make sure when returning to this component, the very first page is loaded
    this.dataSource.zoekopdrachtResetToFirstPage();
  }
}
