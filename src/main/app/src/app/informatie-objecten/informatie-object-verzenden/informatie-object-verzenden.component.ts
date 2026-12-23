/*
 * SPDX-FileCopyrightText: 2023 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, inject, input, output } from "@angular/core";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatDividerModule } from "@angular/material/divider";
import { MatExpansionPanelActionRow } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer } from "@angular/material/sidenav";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { now, PickedDate, toApiDate } from "../../date-time";
import { ZacDate } from "../../shared/form/date/date";
import { ZacDocuments } from "../../shared/form/documents/documents";
import { ZacFormActions } from "../../shared/form/form-actions/form-actions.component";
import { ZacTextarea } from "../../shared/form/textarea/textarea";
import { GeneratedType } from "../../shared/utils/generated-types";
import { required } from "../../shared/utils/required";
import { InformatieObjectenService } from "../informatie-objecten.service";

@Component({
  selector: "zac-informatie-verzenden",
  imports: [
    MatButtonModule,
    MatDividerModule,
    MatExpansionPanelActionRow,
    MatIconModule,
    MatToolbarModule,
    ReactiveFormsModule,
    TranslatePipe,
    ZacDate,
    ZacDocuments,
    ZacFormActions,
    ZacTextarea,
  ],
  standalone: true,
  templateUrl: "./informatie-object-verzenden.component.html",
  styleUrl: "./informatie-object-verzenden.component.less",
})
export class InformatieObjectVerzendenComponent {
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly formBuilder = inject(FormBuilder);

  readonly zaak = input.required<GeneratedType<"RestZaak">>();
  readonly sideNav = input.required<MatDrawer>();
  readonly documentSent = output();

  protected readonly documentenQuery = injectQuery(() =>
    this.informatieObjectenService.listInformatieobjectenVoorVerzenden(
      this.zaak().uuid,
    ),
  );

  protected readonly form = this.formBuilder.group({
    documenten: this.formBuilder.control<
      GeneratedType<"RestEnkelvoudigInformatieobject">[]
    >([], [Validators.required]),
    verzenddatum: this.formBuilder.control<PickedDate | null>(now(), [
      Validators.required,
    ]),
    toelichting: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(1000),
    ]),
  });

  protected readonly verzendenMutation = injectMutation(() => ({
    ...this.informatieObjectenService.verzenden(),
    onSuccess: () => this.documentSent.emit(),
  }));

  protected submit() {
    const { documenten, verzenddatum, toelichting } = this.form.value;

    this.verzendenMutation.mutate({
      zaakUuid: this.zaak().uuid,
      verzenddatum: required(toApiDate(verzenddatum), "verzenddatum"),
      informatieobjecten: documenten?.map(({ uuid }) => uuid) ?? [],
      toelichting,
    });
  }
}
