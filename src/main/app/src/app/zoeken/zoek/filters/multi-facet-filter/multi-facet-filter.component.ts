/*
 * SPDX-FileCopyrightText: 2021-2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { LowerCasePipe } from "@angular/common";
import {
  Component,
  inject,
  input,
  OnInit,
  output,
  signal,
} from "@angular/core";
import { FormBuilder, FormControl, ReactiveFormsModule } from "@angular/forms";
import { MatCardModule } from "@angular/material/card";
import { MatCheckboxModule } from "@angular/material/checkbox";
import { MatIconModule } from "@angular/material/icon";
import { TranslatePipe } from "@ngx-translate/core";
import { ZacNarrowMatCheckboxDirective } from "../../../../shared/material/narrow-checkbox.directive";
import { I18nKeyPipe } from "../../../../shared/pipes/i18n-key.pipe";
import { ReadMoreComponent } from "../../../../shared/read-more/read-more.component";
import { GeneratedType } from "../../../../shared/utils/generated-types";

@Component({
  selector: "zac-multi-facet-filter",
  templateUrl: "./multi-facet-filter.component.html",
  styleUrls: ["./multi-facet-filter.component.less"],
  standalone: true,
  imports: [
    I18nKeyPipe,
    LowerCasePipe,
    ReactiveFormsModule,
    MatCardModule,
    MatCheckboxModule,
    MatIconModule,
    TranslatePipe,
    ZacNarrowMatCheckboxDirective,
    ReadMoreComponent,
  ],
})
export class MultiFacetFilterComponent implements OnInit {
  readonly filter = input.required<GeneratedType<"FilterParameters">>();
  readonly opties = input.required<GeneratedType<"FilterResultaat">[]>();
  readonly label = input.required<string>();
  readonly changed = output<GeneratedType<"FilterParameters">>();

  private readonly formBuilder = inject(FormBuilder);

  protected formGroup = this.formBuilder.group<{
    [key: string]: FormControl<boolean | null>;
  }>({});

  protected readonly inverse = signal(false);
  private selected: string[] = [];

  /* veld: prefix */
  protected VERTAALBARE_FACETTEN: Record<string, string> = {
    TAAK_STATUS: "taak.status.",
    TYPE: "type.",
    TOEGEKEND: "zoeken.filter.ja-nee.",
    ZAAK_INDICATIES: "indicatie.",
    DOCUMENT_INDICATIES: "indicatie.",
    DOCUMENT_STATUS: "informatieobject.status.",
    ZAAK_VERTROUWELIJKHEIDAANDUIDING: "vertrouwelijkheidaanduiding.",
    ZAAK_ARCHIEF_NOMINATIE: "archief-nominatie.",
  } as const;

  ngOnInit(): void {
    const filter = this.filter();
    this.inverse.set(
      filter?.inverse === true || String(filter?.inverse) === "true",
    );
    this.selected = filter?.values ?? [];
    this.opties().forEach((value) => {
      this.formGroup.addControl(
        value.naam,
        new FormControl(!!this.selected.find((s) => s === value.naam)),
      );
    });
  }

  protected checkboxChange(): void {
    const checked = Object.keys(this.formGroup.controls).reduce<string[]>(
      (acc, key) => {
        if (this.formGroup.controls[key].value) acc.push(key);
        return acc;
      },
      [],
    );
    this.changed.emit({
      values: checked,
      inverse: this.inverse(),
    });
  }

  protected isVertaalbaar(veld: string): boolean {
    return (
      this.VERTAALBARE_FACETTEN[
        veld as keyof typeof this.VERTAALBARE_FACETTEN
      ] !== undefined
    );
  }

  protected invert() {
    this.inverse.update((inverse) => !inverse);
    if (
      this.opties().some(({ naam }) => this.formGroup.controls[naam]?.value)
    ) {
      this.checkboxChange();
    }
  }
}
