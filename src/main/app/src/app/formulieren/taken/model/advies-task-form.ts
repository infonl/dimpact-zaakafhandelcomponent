/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Service } from "@angular/core";
import { Validators } from "@angular/forms";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { mapStringToDocumentenStrings } from "../../../documenten/document-utils";
import { InformatieObjectenService } from "../../../informatie-objecten/informatie-objecten.service";
import { FormField } from "../../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { AbstractTaskForm } from "./abstract-task-form";

@Service()
export class AdviesTaskForm extends AbstractTaskForm {
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly queryClient = inject(QueryClient);

  async requestForm(zaak: GeneratedType<"RestZaak">): Promise<FormField[]> {
    const documenten = await this.queryClient.query(
      this.informatieObjectenService.listEnkelvoudigInformatieobjecten({
        zaakUUID: zaak.uuid,
      }),
    );

    return [
      {
        type: "textarea",
        key: "vraag",
        control: this.formBuilder.control("", [
          Validators.required,
          Validators.maxLength(1000),
        ]),
      },
      {
        type: "documents",
        key: "relevanteDocumenten",
        options: documenten,
        viewDocumentInNewTab: true,
      },
    ];
  }

  async handleForm(taak: GeneratedType<"RestTask">): Promise<FormField[]> {
    const relevanteDocumentenUUIDs = mapStringToDocumentenStrings(
      taak.taakdata?.["relevanteDocumenten"],
    );

    const relevanteDocumenten = await this.queryClient.query(
      this.informatieObjectenService.listEnkelvoudigInformatieobjecten({
        zaakUUID: taak.zaakUuid,
        informatieobjectUUIDs: relevanteDocumentenUUIDs,
      }),
    );

    const tabellen: Partial<typeof taak.tabellen> = taak.tabellen;
    const adviesControl = this.formBuilder.control(taak.taakdata?.["advies"], [
      Validators.required,
    ]);

    return [
      {
        type: "plain-text",
        key: "intro",
        control: this.formBuilder.control("msg.advies.behandelen"),
      },
      {
        type: "plain-text",
        key: "vraag",
        label: "vraag",
      },
      {
        type: "documents",
        key: "relevanteDocumenten",
        readonly: true,
        options: relevanteDocumenten,
      },
      {
        type: "radio",
        key: "advies",
        options: tabellen["ADVIES"] ?? [],
        control: adviesControl,
      },
    ];
  }
}
