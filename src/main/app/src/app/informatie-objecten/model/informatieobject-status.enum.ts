/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../../shared/utils/generated-types";

export const InformatieobjectStatus = {
  IN_BEWERKING: "IN_BEWERKING",
  TER_VASTSTELLING: "TER_VASTSTELLING",
  DEFINITIEF: "DEFINITIEF",
  GEARCHIVEERD: "GEARCHIVEERD",
} as const satisfies Record<
  string,
  GeneratedType<"RestInformatieobjectStatus">
>;
export type InformatieobjectStatus =
  (typeof InformatieobjectStatus)[keyof typeof InformatieobjectStatus];
