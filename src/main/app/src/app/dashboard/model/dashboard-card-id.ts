/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../../shared/utils/generated-types";

/* These are the available dashboard cards.*/
export const DashboardCardId = {
  MIJN_DOCUMENTEN_NIEUW: "MIJN_DOCUMENTEN_NIEUW",
  MIJN_TAKEN: "MIJN_TAKEN",
  MIJN_TAKEN_NIEUW: "MIJN_TAKEN_NIEUW",
  MIJN_ZAKEN: "MIJN_ZAKEN",
  MIJN_ZAKEN_NIEUW: "MIJN_ZAKEN_NIEUW",
  MIJN_ZAKEN_WAARSCHUWING: "MIJN_ZAKEN_WAARSCHUWING",
} as const satisfies {
  [ID in GeneratedType<"DashboardCardId">]: ID;
};
export type DashboardCardId = GeneratedType<"DashboardCardId">;
