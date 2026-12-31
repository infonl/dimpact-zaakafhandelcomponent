/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import {
  booleanAttribute,
  Component,
  effect,
  inject,
  input,
} from "@angular/core";
import { AbstractControl, ReactiveFormsModule } from "@angular/forms";
import { MatIconAnchor } from "@angular/material/button";
import { MatCheckboxModule } from "@angular/material/checkbox";
import { MatIconModule } from "@angular/material/icon";
import { MatProgressSpinnerModule } from "@angular/material/progress-spinner";
import { MatTableDataSource, MatTableModule } from "@angular/material/table";
import { TranslatePipe } from "@ngx-translate/core";
import { InformatieObjectenService } from "../../../informatie-objecten/informatie-objecten.service";
import { TypedMatCellDefDirective } from "../../directives/typed-mat-cell-def.directive";
import { DocumentIconComponent } from "../../document-icon/document-icon.component";
import { IndicatiesLayout } from "../../indicaties/indicaties.component";
import { InformatieObjectIndicatiesComponent } from "../../indicaties/informatie-object-indicaties/informatie-object-indicaties.component";
import { BestandsomvangPipe } from "../../pipes/bestandsomvang.pipe";
import { I18nKeyPipe } from "../../pipes/i18n-key.pipe";
import { GeneratedType } from "../../utils/generated-types";
import { MultiInputFormField } from "../BaseFormField";

@Component({
  selector: "zac-documents",
  imports: [
    I18nKeyPipe,
    BestandsomvangPipe,
    DocumentIconComponent,
    InformatieObjectIndicatiesComponent,
    MatCheckboxModule,
    MatIconAnchor,
    MatIconModule,
    MatProgressSpinnerModule,
    MatTableModule,
    TypedMatCellDefDirective,
    ReactiveFormsModule,
    TranslatePipe,
  ],
  standalone: true,
  templateUrl: "./documents.html",
  styleUrl: "./documents.less",
})
export class ZacDocuments<
  Form extends Record<string, AbstractControl>,
  Key extends keyof Form,
  Option extends GeneratedType<"RestEnkelvoudigInformatieobject">,
> extends MultiInputFormField<Form, Key, Option, () => string> {
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );

  protected readonly indicatiesLayout = IndicatiesLayout;

  protected readonly selectLabel = input<string>();
  readonly viewDocumentInNewTab = input(false, {
    transform: booleanAttribute,
  });

  protected dataSource = new MatTableDataSource<Option>();
  protected columnsWithSelect = [
    "select",
    "titel",
    "documentType",
    "status",
    "versie",
    "auteur",
    "creatiedatum",
    "bestandsomvang",
    "indicaties",
    "url",
  ] as const;

  constructor() {
    super();

    effect(() => {
      this.dataSource.data = this.availableOptions();
    });
  }

  // Documents are matched on their uuid rather than on object identity, because the
  // control's value and the options are often fetched separately
  protected override compareWith = (a: Option, b?: Option | null) => {
    const compare = this.compare();
    if (compare) return compare.call(this, a, b);

    return Boolean(a.uuid) && a.uuid === b?.uuid;
  };

  protected isChecked(option: Option) {
    return this.selectedOptions().some((selected) =>
      this.compareWith(selected, option),
    );
  }

  protected onToggleOption(option: Option) {
    const control = this.control();
    const selected = this.selectedOptions();
    const updated = this.isChecked(option)
      ? selected.filter((it) => !this.compareWith(it, option))
      : [...selected, option];

    control?.setValue(updated as unknown as Option);
    control?.markAsDirty();
  }

  private selectedOptions() {
    return (this.value() as unknown as Option[] | null) ?? [];
  }

  protected viewLink(option: Option) {
    return `/informatie-objecten/${option.uuid}`;
  }

  protected downloadLink(option: Option) {
    if (!option.uuid) return null;
    return this.informatieObjectenService.getDownloadURL(option.uuid);
  }
}
