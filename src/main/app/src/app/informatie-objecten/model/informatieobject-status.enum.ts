/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

/**
 * @deprecated - use the `GeneratedType`
 */
export const InformatieobjectStatus = {
  IN_BEWERKING: "in_bewerking",
  TER_VASTSTELLING: "ter_vaststelling",
  DEFINITIEF: "definitief",
  GEARCHIVEERD: "gearchiveerd",
} as const;
export type InformatieobjectStatus =
  (typeof InformatieobjectStatus)[keyof typeof InformatieobjectStatus];
