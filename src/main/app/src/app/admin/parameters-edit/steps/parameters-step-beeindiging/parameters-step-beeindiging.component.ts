/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, inject, input } from "@angular/core";
import { FormControl, FormGroup, ReactiveFormsModule } from "@angular/forms";
import { MatCardModule } from "@angular/material/card";
import { MatTableModule } from "@angular/material/table";
import { TranslateDirective, TranslatePipe } from "@ngx-translate/core";
import { injectQuery } from "@tanstack/angular-query-experimental";
import { UtilService } from "../../../../core/service/util.service";
import { TypedMatCellDefDirective } from "../../../../shared/directives/typed-mat-cell-def.directive";
import { ZacCheckbox } from "../../../../shared/form/checkbox/checkbox";
import { ZacSelect } from "../../../../shared/form/select/select";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { ZaakafhandelParametersService } from "../../../zaakafhandel-parameters.service";
import {
  createZaakbeeindigRedenForm,
  ZaakbeeindigingForm,
  ZaakbeeindigRedenForm,
} from "./zaakbeeindiging-form";

type ZaakbeeindigingRow = {
  /** `null` for the row of the zaak niet ontvankelijk, which is always chosen */
  naam: string | null;
  /** `null` for the row of the zaak niet ontvankelijk, whose resultaattype lives on the step form itself */
  redenForm: ZaakbeeindigRedenForm | null;
};

@Component({
  selector: "zac-parameters-step-beeindiging",
  templateUrl: "./parameters-step-beeindiging.component.html",
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatTableModule,
    TypedMatCellDefDirective,
    TranslateDirective,
    TranslatePipe,
    ZacCheckbox,
    ZacSelect,
  ],
})
export class ParametersStepBeeindigingComponent {
  readonly form = input.required<ZaakbeeindigingForm>();
  readonly zaaktypeUuid = input.required<string>();

  private readonly zaakafhandelParametersService = inject(
    ZaakafhandelParametersService,
  );
  private readonly utilService = inject(UtilService);

  private readonly zaakbeeindigRedenenQuery = injectQuery(() =>
    this.zaakafhandelParametersService.listZaakbeeindigRedenen(),
  );
  protected readonly resultaattypesQuery = injectQuery(() =>
    this.zaakafhandelParametersService.listResultaattypes(this.zaaktypeUuid()),
  );

  protected readonly zaakNietOntvankelijkSelectedForm = new FormGroup({
    selected: new FormControl(true, { nonNullable: true }),
  });

  protected readonly rows = computed<ZaakbeeindigingRow[]>(() => [
    { naam: null, redenForm: null },
    ...(this.zaakbeeindigRedenenQuery.data() ?? []).map(
      (zaakbeeindigReden) => ({
        naam: zaakbeeindigReden.naam ?? "",
        redenForm: this.redenForm(zaakbeeindigReden),
      }),
    ),
  ]);

  protected readonly compareObject = (a: unknown, b: unknown) =>
    this.utilService.compare(a, b);

  private redenForm(
    zaakbeeindigReden: GeneratedType<"RestZaakbeeindigReden">,
  ): ZaakbeeindigRedenForm {
    const redenen = this.form().controls.redenen;
    const existing = redenen.controls.find(
      ({ controls }) =>
        controls.zaakbeeindigReden.value.id === zaakbeeindigReden.id,
    );
    if (existing) return existing;

    const redenForm = createZaakbeeindigRedenForm({
      zaakbeeindigReden,
      resultaattype: null,
      selected: false,
    });
    redenen.push(redenForm, { emitEvent: false });
    return redenForm;
  }
}
