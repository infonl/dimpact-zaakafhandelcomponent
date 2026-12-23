/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from "@angular/core";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatDividerModule } from "@angular/material/divider";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer } from "@angular/material/sidenav";
import { MatSortModule } from "@angular/material/sort";
import { MatTableDataSource, MatTableModule } from "@angular/material/table";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { GeneratedType } from "src/app/shared/utils/generated-types";
import {
  LINKABLE_ZAKEN_PAGINATION_SIZE,
  ZoekenService,
} from "src/app/zoeken/zoeken.service";
import { OntkoppeldeDocumentenService } from "../../documenten/ontkoppelde-documenten.service";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { trackControl } from "../../shared/form/control-state";
import { ZacInput } from "../../shared/form/input/input";
import { PutBody } from "../../shared/http/http-client";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { required } from "../../shared/utils/required";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";
import { InformatieObjectenService } from "../informatie-objecten.service";

type DocumentAction = "actie.document.koppelen" | "actie.document.verplaatsen";

@Component({
  selector: "zac-informatie-object-link",
  imports: [
    ZaakIdentificatieComponent,
    ReactiveFormsModule,
    MatButtonModule,
    MatDividerModule,
    MatExpansionModule,
    MatIconModule,
    MatSortModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatToolbarModule,
    TranslatePipe,
    ZacInput,
    EmptyPipe,
  ],
  standalone: true,
  templateUrl: "./informatie-object-link.component.html",
  styleUrl: "./informatie-object-link.component.less",
})
export class InformatieObjectLinkComponent {
  private readonly zoekenService = inject(ZoekenService);
  private readonly informatieObjectService = inject(InformatieObjectenService);
  private readonly ontkoppeldeDocumentenService = inject(
    OntkoppeldeDocumentenService,
  );
  private readonly translate = inject(TranslateService);
  private readonly formBuilder = inject(FormBuilder);

  private readonly queryClient = inject(QueryClient);

  readonly infoObject = input<GeneratedType<
    | "RestDetachedDocument"
    | "RestInboxDocument"
    | "RestEnkelvoudigInformatieobject"
  > | null>(null);
  readonly bulkDocuments = input<GeneratedType<"RestDetachedDocument">[]>([]);
  readonly sideNav = input.required<MatDrawer>();
  readonly source = input.required<string>();
  readonly actionLabel = input.required<DocumentAction>();
  readonly bulkLinkFinished = output<{ notLinkedIds: number[] }>();

  private readonly informatieobjectTypeUuids = computed(() => {
    const bulkDocuments = this.bulkDocuments();
    const documents =
      bulkDocuments.length > 0 ? bulkDocuments : [this.infoObject()];
    return [
      ...new Set(
        documents
          .map((document) => document?.informatieobjectTypeUUID)
          .filter((uuid): uuid is string => !!uuid),
      ),
    ];
  });

  protected readonly intro = computed(() => {
    const bulkDocuments = this.bulkDocuments();
    if (bulkDocuments.length > 0) {
      return this.translate.instant(
        `informatieobject.koppelen.bulk.uitleg${bulkDocuments.length === 1 ? ".enkelvoud" : ""}`,
        {
          aantal: bulkDocuments.length,
        },
      );
    }

    const infoObject: Partial<
      Record<
        "identificatie" | "documentID" | "enkelvoudiginformatieobjectID",
        string | null
      >
    > | null = this.infoObject();
    if (!infoObject) return "";

    return this.translate.instant("informatieobject.koppelen.uitleg", {
      documentID:
        infoObject.identificatie ||
        infoObject.documentID ||
        infoObject.enkelvoudiginformatieobjectID,
    });
  });

  protected readonly actionIcon = computed(() =>
    this.actionLabel() === "actie.document.koppelen" ? "link" : "move_item",
  );

  protected cases = new MatTableDataSource<
    GeneratedType<"RestZaakKoppelenZoekObject">
  >();
  private readonly searchCriteria = signal<
    PutBody<"/rest/zoeken/zaken"> | undefined
  >(undefined);
  private readonly casesQuery = injectQuery(() => ({
    ...this.zoekenService.listDocumentKoppelbareZaken(
      this.searchCriteria() ?? {
        zaakIdentificator: "",
        informationObjectTypeUuids: [],
        page: 0,
        rows: LINKABLE_ZAKEN_PAGINATION_SIZE,
      },
    ),
    enabled: this.searchCriteria() !== undefined,
  }));
  protected readonly foundCases = computed(
    () =>
      (this.casesQuery.data()?.resultaten ??
        []) as GeneratedType<"RestZaakKoppelenZoekObject">[],
  );
  protected readonly totalCases = computed(
    () => this.casesQuery.data()?.totaal ?? 0,
  );
  protected readonly loading = computed(() => this.casesQuery.isFetching());
  protected caseColumns = [
    "identificatie",
    "zaaktypeOmschrijving",
    "statustypeOmschrijving",
    "omschrijving",
    "acties",
  ] as const;

  protected form = this.formBuilder.group({
    caseSearch: this.formBuilder.control<string | null>(null, [
      Validators.required,
      Validators.minLength(2),
    ]),
  });

  private readonly readForm = trackControl(signal(this.form));
  protected readonly formInvalid = this.readForm((form) => form.invalid);

  protected readonly linkDocumentMutation = injectMutation(() => ({
    ...this.informatieObjectService.linkDocumentToCaseMutation(),
    onSuccess: () => this.close(),
  }));

  protected readonly linkOntkoppeldeDocumentenMutation = injectMutation(() => ({
    ...this.ontkoppeldeDocumentenService.linkOntkoppeldeDocumenten(),
    onSuccess: (result) => {
      this.close();
      this.bulkLinkFinished.emit({
        notLinkedIds: result.mislukt.map(({ id }) => id),
      });
    },
    onError: (_error, { ids }) =>
      this.bulkLinkFinished.emit({ notLinkedIds: ids }),
  }));

  constructor() {
    effect(() => {
      this.bulkDocuments();
      if (this.infoObject()) {
        untracked(() => this.reset());
      }
    });

    effect(() => {
      this.cases.data = this.foundCases();
    });
  }

  protected searchCases() {
    const informationObjectTypeUuids = this.informatieobjectTypeUuids();
    if (informationObjectTypeUuids.length === 0) return;

    const { caseSearch } = this.form.value;
    const criteria = {
      zaakIdentificator: required(caseSearch, "caseSearch"),
      informationObjectTypeUuids,
      page: 0,
      rows: LINKABLE_ZAKEN_PAGINATION_SIZE,
    };
    this.searchCriteria.set(criteria);
  }

  protected selectCase(row: GeneratedType<"RestZaakKoppelenZoekObject">) {
    if (this.isLinkRunning()) return;

    if (this.bulkDocuments().length > 0) {
      this.linkBulkDocuments(row);
      return;
    }

    this.linkDocumentMutation.mutate({
      documentUUID: this.getDocumentUUID(),
      bron: this.source(),
      nieuweZaakID: row.identificatie ?? "",
      actie:
        this.actionLabel() === "actie.document.koppelen"
          ? "koppelen"
          : "verplaatsen",
      documentTitel: this.infoObject()?.titel,
    });
  }

  protected isLinking(row: GeneratedType<"RestZaakKoppelenZoekObject">) {
    return (
      (this.linkOntkoppeldeDocumentenMutation.isPending() &&
        this.linkOntkoppeldeDocumentenMutation.variables().nieuweZaakID ===
          row.identificatie) ||
      (this.linkDocumentMutation.isPending() &&
        this.linkDocumentMutation.variables().nieuweZaakID ===
          row.identificatie)
    );
  }

  /**
   * Asks the cache because the `isPending` signals of a mutation only follow a
   * tick after `mutate`, which lets a second click in the same tick through.
   */
  private isLinkRunning() {
    return [
      this.informatieObjectService.linkDocumentToCaseMutation(),
      this.ontkoppeldeDocumentenService.linkOntkoppeldeDocumenten(),
    ].some(
      ({ mutationKey }) => this.queryClient.isMutating({ mutationKey }) > 0,
    );
  }

  private linkBulkDocuments(row: GeneratedType<"RestZaakKoppelenZoekObject">) {
    const documenten = this.bulkDocuments();
    this.linkOntkoppeldeDocumentenMutation.mutate({
      ids: documenten.map(({ id }) => id),
      nieuweZaakID: row.identificatie ?? "",
      documenten,
    });
  }

  private getDocumentUUID(): string {
    const infoObject = this.infoObject();
    if (!infoObject) return "";
    if ("uuid" in infoObject) return infoObject.uuid;
    if ("documentUUID" in infoObject) return infoObject.documentUUID ?? "";
    if ("enkelvoudiginformatieobjectUUID" in infoObject)
      return infoObject.enkelvoudiginformatieobjectUUID ?? "";
    return "";
  }

  protected close() {
    void this.sideNav().close();
    this.reset();
  }

  protected isUnlinkable(row: GeneratedType<"RestZaakKoppelenZoekObject">) {
    return !!row.nietKoppelbaarReden || row.identificatie === this.source();
  }

  protected reset() {
    this.form.reset();
    this.searchCriteria.set(undefined);
  }
}
