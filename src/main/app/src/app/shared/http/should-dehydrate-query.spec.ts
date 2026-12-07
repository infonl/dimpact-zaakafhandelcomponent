/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  type Query,
  QueryClient,
  type QueryStatus,
} from "@tanstack/angular-query-experimental";
import { createAsyncStoragePersister } from "@tanstack/query-async-storage-persister";
import { persistQueryClientRestore } from "@tanstack/query-persist-client-core";
import { fromPartial } from "src/test-helpers";
import {
  PERSISTED_READS_VERSION,
  shouldDehydrateQuery,
} from "./should-dehydrate-query";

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

  it("drops the logged-in user that an earlier version of ZAC persisted in the tab", async () => {
    const storage = new Map<string, string>();
    storage.set(
      "zac:tanstack:query",
      JSON.stringify({
        buster: "",
        timestamp: Date.now(),
        clientState: {
          mutations: [],
          queries: [
            {
              queryKey: ["/rest/identity/loggedInUser"],
              queryHash: '["/rest/identity/loggedInUser"]',
              state: {
                data: { id: "fakePreviousUser" },
                dataUpdatedAt: Date.now(),
                status: "success",
                fetchStatus: "idle",
              },
            },
          ],
        },
      }),
    );
    const queryClient = new QueryClient();

    await persistQueryClientRestore({
      queryClient,
      persister: createAsyncStoragePersister({
        storage: {
          getItem: (key) => storage.get(key) ?? null,
          setItem: (key, value) => void storage.set(key, value),
          removeItem: (key) => void storage.delete(key),
        },
        key: "zac:tanstack:query",
      }),
      buster: PERSISTED_READS_VERSION,
    });

    expect(
      queryClient.getQueryData(["/rest/identity/loggedInUser"]),
    ).toBeUndefined();
  });
});
