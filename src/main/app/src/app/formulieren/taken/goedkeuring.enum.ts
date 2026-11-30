/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

export const GOEDKEURINGEN = [
  "AKKOORD",
  "NIET_AKKOORD",
  "GEDEELTELIJK_AKKOORD",
] as const;

export type Goedkeuring = (typeof GOEDKEURINGEN)[number];
