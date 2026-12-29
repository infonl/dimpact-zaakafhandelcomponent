/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { SortDirection } from "@angular/material/sort";
import { GeneratedType } from "./generated-types";

type SorteerRichting = GeneratedType<"SorteerRichting">;

export function toSorteerRichting(
  sortDirection: SortDirection,
): SorteerRichting | null {
  switch (sortDirection) {
    case "asc":
      return "ASC";
    case "desc":
      return "DESC";
    case "":
      return null;
  }
}

export function toSortDirection(
  sorteerRichting?: SorteerRichting | null,
): SortDirection {
  switch (sorteerRichting) {
    case "ASC":
      return "asc";
    case "DESC":
      return "desc";
    default:
      return "";
  }
}
