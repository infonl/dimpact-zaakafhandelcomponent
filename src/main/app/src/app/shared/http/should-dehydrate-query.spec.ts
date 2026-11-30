/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import type { Query, QueryStatus } from "@tanstack/angular-query-experimental";
import { fromPartial } from "src/test-helpers";
import { shouldDehydrateQuery } from "./should-dehydrate-query";

const createQuery = (url: string, status: QueryStatus) =>
  fromPartial<Query>({ queryKey: [url], state: { status } });

describe(shouldDehydrateQuery.name, () => {
  it("persists a successful query of the file types", () => {
    expect(
      shouldDehydrateQuery(
        createQuery("/rest/configuratie/file-types", "success"),
      ),
    ).toBe(true);
  });

  it("does not persist the logged-in user, so that a new page load reads the user's current roles", () => {
    expect(
      shouldDehydrateQuery(
        createQuery("/rest/identity/loggedInUser", "success"),
      ),
    ).toBe(false);
  });

  it.each<QueryStatus>(["pending", "error"])(
    "does not persist a query with status %s",
    (status) => {
      expect(
        shouldDehydrateQuery(
          createQuery("/rest/configuratie/file-types", status),
        ),
      ).toBe(false);
    },
  );

  it("does not persist a successful query for an endpoint that is not listed", () => {
    expect(
      shouldDehydrateQuery(createQuery("/rest/zaken/zaak/{uuid}", "success")),
    ).toBe(false);
  });
});
