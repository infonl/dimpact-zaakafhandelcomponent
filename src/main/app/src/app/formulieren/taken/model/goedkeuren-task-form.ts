/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable } from "@angular/core";
import { FormGroup, Validators } from "@angular/forms";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { defer, map } from "rxjs";
import { mapStringToDocumentenStrings } from "../../../documenten/document-utils";
import { InformatieObjectenService } from "../../../informatie-objecten/informatie-objecten.service";
import { FormField } from "../../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { toI18nKey } from "../../../shared/utils/i18n-key";
import { GOEDKEURINGEN } from "../goedkeuring";
import { AbstractTaskForm } from "./abstract-task-form";

@Injectable({
  providedIn: "root",
})
export class GoedkeurenTaskForm extends AbstractTaskForm {
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly queryClient = inject(QueryClient);

  async requestForm(zaak: GeneratedType<"RestZaak">): Promise<FormField[]> {
    const documentenQuery =
      this.informatieObjectenService.listEnkelvoudigInformatieobjecten({
        zaakUUID: zaak.uuid,
      });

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
        options: defer(() => this.queryClient.query(documentenQuery)).pipe(
          map(
            (documenten: GeneratedType<"RestEnkelvoudigInformatieobject">[]) =>
              documenten.filter((document) => !document.ondertekening),
          ),
        ),
      },
    ];
  }

  /**
   * What the task actually signed: the documents it put forward for signing that carry a
   * signature now. Re-reading all relevante documenten and dropping the signed ones would
   * show exactly the opposite.
   */
  private async readSignedDocuments(taak: GeneratedType<"RestTask">) {
    const signedDocumentUUIDs = mapStringToDocumentenStrings(
      taak.taakdata?.["ondertekenen"],
    );

    const documents = await this.queryClient.query(
      this.informatieObjectenService.listEnkelvoudigInformatieobjecten({
        zaakUUID: taak.zaakUuid,
        informatieobjectUUIDs: signedDocumentUUIDs,
      }),
    );

    return documents.filter((document) => document.ondertekening);
  }

  /** Already signed documents cannot be offered for signing again */
  private async readDocumentsAwaitingSignature(
    taak: GeneratedType<"RestTask">,
    relevantDocumentUUIDs: string[],
  ) {
    const documents = await this.queryClient.query(
      this.informatieObjectenService.listEnkelvoudigInformatieobjecten({
        zaakUUID: taak.zaakUuid,
        informatieobjectUUIDs: relevantDocumentUUIDs,
      }),
    );

    return documents.filter((document) => !document.ondertekening);
  }

  /**
   * Completing signs the chosen documents, which changes what this form should show: the
   * record of what was signed instead of a choice of what to sign.
   */
  override async onTaskCompleted(
    taak: GeneratedType<"RestTask">,
    form: FormGroup,
    formFields: FormField[],
  ) {
    const ondertekenenField = formFields.find(
      (formField) => formField.key === "ondertekenen",
    );
    if (ondertekenenField?.type !== "documents") return formFields;

    const signedDocuments = await this.readSignedDocuments(taak);
    form.get("ondertekenen")?.setValue(signedDocuments);
    return formFields.map((formField) =>
      formField === ondertekenenField
        ? { ...ondertekenenField, options: signedDocuments }
        : formField,
    );
  }

  async handleForm(taak: GeneratedType<"RestTask">): Promise<FormField[]> {
    const goedkeurenControl = this.formBuilder.control(
      taak.taakdata?.["goedkeuren"],
      [Validators.required],
    );

    const checkedDocuments = mapStringToDocumentenStrings(
      taak.taakdata?.["ondertekenen"],
    );

    const relevantDocumentUUIDs = mapStringToDocumentenStrings(
      taak.taakdata?.["relevanteDocumenten"],
    );

    const readonly = taak.status === "AFGEROND" || !taak.rechten?.canWijzigen;

    const documentsToSign = readonly
      ? await this.readSignedDocuments(taak)
      : await this.readDocumentsAwaitingSignature(taak, relevantDocumentUUIDs);

    const initiallyCheckedDocuments = documentsToSign.filter((document) =>
      checkedDocuments.some((uuid) => uuid === document.uuid),
    );

    const documentsToSignControl = this.formBuilder.control(
      initiallyCheckedDocuments,
    );

    return [
      {
        type: "plain-text",
        key: "intro",
        control: this.formBuilder.control(
          this.translateService.instant("msg.goedkeuring.behandelen", {
            zaaknummer: taak.zaakIdentificatie,
          }),
        ),
      },
      {
        type: "plain-text",
        key: "vraag",
        label: "vraag",
      },
      {
        type: "documents",
        key: "ondertekenen",
        options: documentsToSign,
        control: documentsToSignControl,
      },
      {
        type: "radio",
        key: "goedkeuren",
        options: GOEDKEURINGEN.map((value) => `goedkeuren.${value}`),
        optionDisplayValue: (option) => toI18nKey(String(option)),
        control: goedkeurenControl,
      },
    ];
  }
}
