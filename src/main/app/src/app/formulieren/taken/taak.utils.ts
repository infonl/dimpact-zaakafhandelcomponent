/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { AbstractControl, FormGroup } from "@angular/forms";
import { isPickedDate, toApiDate } from "../../date-time";
import { mapDocumentenToString } from "../../documenten/document-utils";
import { GeneratedType } from "../../shared/utils/generated-types";

type ControlMapOptions = {
  documentKey: keyof GeneratedType<"RestEnkelvoudigInformatieobject">;
};

export type OptionValue = {
  key: unknown;
  value: unknown;
};

function mapControlToTaskDataValue(
  control: AbstractControl,
  options: ControlMapOptions = { documentKey: "uuid" },
): string {
  const value: unknown = control.value;
  if (value === null || value === undefined) return "";
  if (isPickedDate(value)) return toApiDate(value) ?? "";
  switch (typeof value) {
    case "boolean":
    case "string":
    case "number":
    case "bigint":
      return String(value);
    case "object":
      if (Array.isArray(value)) {
        // For now, we can assume it is an array of documents
        const documents = value.map(
          (document: Record<ControlMapOptions["documentKey"], string>) =>
            document[options.documentKey],
        );
        return mapDocumentenToString(documents);
      }

      // Options which have a `key` and `value` property
      if ("key" in value && "value" in value) return String(value.value);

      // html-text editor
      if ("body" in value) return value.body as string;
      return JSON.stringify(value); // Fallback
    default:
      return String(value);
  }
}

type MapFormGroupToTaskDataOptions = {
  ignoreKeys?: string[];
  mapControlOptions?: ControlMapOptions;
};

export function mapFormGroupToTaskData(
  formGroup: FormGroup,
  options: MapFormGroupToTaskDataOptions,
) {
  return Object.entries(formGroup.controls).reduce<Record<string, string>>(
    (acc, [key, control]) => {
      if (options.ignoreKeys?.includes(key)) return acc; // Not task data
      acc[key] = mapControlToTaskDataValue(control, options.mapControlOptions);
      return acc;
    },
    {},
  );
}

type ToelichtingMapping<
  Data extends Record<string, string> = Record<string, string>,
> = {
  uitkomst: keyof Data;
  bijlagen?: keyof Data;
  opmerking?: keyof Data;
};

const DEFAULT_TOELICHTING_MAPPING: ToelichtingMapping = {
  uitkomst: "uitkomst",
  bijlagen: "bijlagen",
  opmerking: "toelichting",
};

function getToelichtingMapping(
  taak: GeneratedType<"RestTask">,
): ToelichtingMapping {
  switch (taak.formulierDefinitieId) {
    case "DEFAULT_TAAKFORMULIER":
      return {
        ...DEFAULT_TOELICHTING_MAPPING,
        uitkomst: "afhandeling",
      };
    case "GOEDKEUREN":
      return {
        ...DEFAULT_TOELICHTING_MAPPING,
        uitkomst: "goedkeuren",
      };
    case "AANVULLENDE_INFORMATIE":
      return {
        ...DEFAULT_TOELICHTING_MAPPING,
        uitkomst: "aanvullendeInformatie",
      };
    case "ADVIES":
      return {
        ...DEFAULT_TOELICHTING_MAPPING,
        uitkomst: "advies",
      };
    case "EXTERN_ADVIES_VASTLEGGEN":
    case "EXTERN_ADVIES_MAIL":
      return {
        ...DEFAULT_TOELICHTING_MAPPING,
        uitkomst: "externAdvies",
      };
    case "DOCUMENT_VERZENDEN_POST":
      return {
        ...DEFAULT_TOELICHTING_MAPPING,
        uitkomst: "verzonden",
      };
    default:
      throw new Error(
        `Unknown formulierDefinitie: ${String(taak.formulierDefinitieId)}`,
      );
  }
}

export function mapTaskdataToTaskInformation(
  taskData: Record<string, string>,
  taak: GeneratedType<"RestTask">,
) {
  const mapping = getToelichtingMapping(taak);
  return {
    uitkomst: taskData[mapping.uitkomst] ?? "",
    bijlagen: mapping.bijlagen ? (taskData[mapping.bijlagen] ?? "") : "",
    opmerking: mapping.opmerking ? (taskData[mapping.opmerking] ?? "") : "",
  };
}
