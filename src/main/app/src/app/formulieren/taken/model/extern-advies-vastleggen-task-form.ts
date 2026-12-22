/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Service } from "@angular/core";
import { Validators } from "@angular/forms";
import { FormField } from "../../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { AbstractTaskForm } from "./abstract-task-form";

@Service()
export class ExternAdviesVastleggenTaskForm extends AbstractTaskForm {
  requestForm(
    _zaak: GeneratedType<"RestZaak">,
  ): Promise<FormField[]> | FormField[] {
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
        type: "input",
        key: "adviseur",
        control: this.formBuilder.control("", [
          Validators.required,
          Validators.maxLength(1000),
        ]),
      },
      {
        type: "textarea",
        key: "bron",
        control: this.formBuilder.control("", [
          Validators.required,
          Validators.maxLength(1000),
        ]),
      },
    ];
  }

  handleForm(
    taak: GeneratedType<"RestTask">,
  ): Promise<FormField[]> | FormField[] {
    return [
      {
        type: "plain-text",
        key: "intro",
        control: this.formBuilder.control(
          "msg.extern.advies.vastleggen.behandelen",
        ),
      },
      {
        type: "plain-text",
        key: "vraag",
        label: "vraag",
      },
      {
        type: "plain-text",
        key: "adviseur",
        label: "adviseur",
      },
      {
        type: "plain-text",
        key: "bron",
        label: "bron",
      },
      {
        type: "textarea",
        key: "externAdvies",
        control: this.formBuilder.control(
          taak.taakdata?.["externAdvies"] ?? "",
          [Validators.required, Validators.maxLength(1000)],
        ),
      },
    ];
  }
}
