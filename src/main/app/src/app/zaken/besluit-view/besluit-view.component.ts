/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, inject, input, output, signal } from "@angular/core";

import { FormBuilder, FormControl, FormGroup } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatDialog } from "@angular/material/dialog";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { MatSortModule } from "@angular/material/sort";
import { MatTableModule } from "@angular/material/table";
import { MatTabsModule } from "@angular/material/tabs";
import { MatTooltipModule } from "@angular/material/tooltip";
import { TranslatePipe } from "@ngx-translate/core";
import { injectQuery } from "@tanstack/angular-query-experimental";
import { DateConditionals } from "src/app/shared/utils/date-conditionals";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { TextIcon } from "../../shared/edit/text-icon";
import { ZacDocuments } from "../../shared/form/documents/documents";
import { BesluitIndicatiesComponent } from "../../shared/indicaties/besluit-indicaties/besluit-indicaties.component";
import { IndicatiesLayout } from "../../shared/indicaties/indicaties.component";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { I18nLabelPipe } from "../../shared/pipes/i18n-label.pipe";
import { MimetypeToExtensionPipe } from "../../shared/pipes/mimetypeToExtension.pipe";
import { ReadMoreComponent } from "../../shared/read-more/read-more.component";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenService } from "../zaken.service";
import { BesluitIntrekkenDialogComponent } from "./besluit-intrekken-dialog/besluit-intrekken-dialog.component";

@Component({
  selector: "zac-besluit-view",
  imports: [
    MatButtonModule,
    MatExpansionModule,
    MatIconModule,
    MatSortModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatTabsModule,
    MatTooltipModule,
    TranslatePipe,
    DatumPipe,
    EmptyPipe,
    I18nKeyPipe,
    I18nLabelPipe,
    MimetypeToExtensionPipe,
    StaticTextComponent,
    ReadMoreComponent,
    BesluitIndicatiesComponent,
    ZacDocuments,
  ],
  standalone: true,
  templateUrl: "./besluit-view.component.html",
  styleUrl: "./besluit-view.component.less",
})
export class BesluitViewComponent {
  private readonly zakenService = inject(ZakenService);
  private readonly dialog = inject(MatDialog);
  private readonly formBuilder = inject(FormBuilder);

  readonly besluiten = input.required<GeneratedType<"RestBesluit">[]>();
  readonly readonly = input.required<boolean>();
  readonly besluitWijzigen = output<GeneratedType<"RestBesluit">>();

  readonly indicatiesLayout = IndicatiesLayout;

  private readonly geopendBesluitUuid = signal<string | null>(null);
  private readonly historieQuery = injectQuery(() => ({
    ...this.zakenService.listBesluitHistorie(this.geopendBesluitUuid() ?? ""),
    enabled: !!this.geopendBesluitUuid(),
  }));

  protected readonly documentenForms = signal<
    Partial<
      Record<
        string,
        FormGroup<{
          documenten: FormControl<
            GeneratedType<"RestEnkelvoudigInformatieobject">[] | null
          >;
        }>
      >
    >
  >({});

  toolTipIcon = new TextIcon(
    DateConditionals.provideFormControlValue(DateConditionals.always),
    "info",
    "toolTip_icon",
    "",
    "pointer",
    true,
  );

  loadBesluitData(uuid: string) {
    this.geopendBesluitUuid.set(uuid);

    if (this.documentenForms()[uuid]) return;
    this.documentenForms.update((documentenForms) => ({
      ...documentenForms,
      [uuid]: this.formBuilder.group({
        documenten: this.formBuilder.control<
          GeneratedType<"RestEnkelvoudigInformatieobject">[] | null
        >([]),
      }),
    }));
  }

  protected historie(besluitUuid: string) {
    if (besluitUuid !== this.geopendBesluitUuid()) return undefined;
    return this.historieQuery.data();
  }

  protected isReadonly(besluit: GeneratedType<"RestBesluit">) {
    return this.readonly() || besluit.isIngetrokken;
  }

  protected intrekken(besluit: GeneratedType<"RestBesluit">) {
    this.dialog.open(BesluitIntrekkenDialogComponent, { data: besluit });
  }
}
