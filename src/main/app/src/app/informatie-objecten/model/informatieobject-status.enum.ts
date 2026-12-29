/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../../shared/utils/generated-types";

export const InformatieobjectStatus = {
  IN_BEWERKING: "in_bewerking",
  TER_VASTSTELLING: "ter_vaststelling",
  DEFINITIEF: "definitief",
  GEARCHIVEERD: "gearchiveerd",
} as const satisfies Record<string, GeneratedType<"StatusEnum">>;
export type InformatieobjectStatus =
  (typeof InformatieobjectStatus)[keyof typeof InformatieobjectStatus];
