/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { toSortDirection, toSorteerRichting } from "./sort-direction";

describe("the sort direction of a Material table and of the REST API", () => {
  it.each([
    { sortDirection: "asc", sorteerRichting: "ASC" },
    { sortDirection: "desc", sorteerRichting: "DESC" },
    { sortDirection: "", sorteerRichting: null },
  ] as const)(
    "converts '$sortDirection' to $sorteerRichting and back",
    ({ sortDirection, sorteerRichting }) => {
      expect(toSorteerRichting(sortDirection)).toBe(sorteerRichting);
      expect(toSortDirection(sorteerRichting)).toBe(sortDirection);
    },
  );
});
