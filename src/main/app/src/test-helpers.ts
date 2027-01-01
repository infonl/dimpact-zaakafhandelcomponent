/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { getDebugNode, type Provider, type Type } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { ActivatedRoute, provideRouter } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import type {
  CreateMutationOptions,
  QueryKey,
} from "@tanstack/angular-query-experimental";
import {
  injectMutation,
  provideQueryClient,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { sleep, testQueryClient } from "../setupJest";
import { ScreenEventSync } from "./app/core/websocket/screen-event-sync";
import { WebsocketService } from "./app/core/websocket/websocket.service";
import { provideZacDateAdapter } from "./app/date-time";
import { RELOAD_PAGE } from "./app/fout-afhandeling/fout-afhandeling.service";
import { GeneratedType } from "./app/shared/utils/generated-types";
import { ZoekenService } from "./app/zoeken/zoeken.service";

type DeepPartial<T> = T extends null | undefined
  ? T
  : T extends object
    ? { [P in keyof T]?: DeepPartial<T[P]> }
    : T;

export const fromPartial = <T,>(partial: NoInfer<DeepPartial<T>>): T =>
  partial as T;

/** TanStack's `injectMutation` for a spec that runs a service's mutation options outside a component. */
export function injectTestMutation<TData, TError, TVariables, TOnMutateResult>(
  options: CreateMutationOptions<TData, TError, TVariables, TOnMutateResult>,
) {
  return TestBed.runInInjectionContext(() => injectMutation(() => options));
}

/**
 * Runs a service's mutation as if the server answered `data`, so its own
 * callbacks and the invalidation of the mutation cache run, without a request.
 */
export async function runMutationOnSuccess<
  TData,
  TError,
  TVariables,
  TOnMutateResult,
>(
  options: CreateMutationOptions<TData, TError, TVariables, TOnMutateResult>,
  variables?: TVariables,
  data?: TData,
) {
  const mutation = injectTestMutation({
    ...options,
    mutationFn: () => Promise.resolve(data as TData),
  });
  // eslint-disable-next-line @typescript-eslint/no-unnecessary-type-assertion -- the compiler rejects the call without it
  await mutation.mutateAsync(variables as TVariables);
}

/**
 * Runs a service's mutation as if the server answered `data`, or failed with
 * `error`. A failure is not reported, so no error dialog opens.
 */
export async function runMutationOnSettled<
  TData,
  TError,
  TVariables,
  TOnMutateResult,
>(
  options: CreateMutationOptions<TData, TError, TVariables, TOnMutateResult>,
  error: TError | null = null,
  variables?: TVariables,
  data?: TData,
) {
  await injectTestMutation({
    ...options,
    mutationFn: () =>
      // eslint-disable-next-line @typescript-eslint/prefer-promise-reject-errors -- a mutation can fail with any TError
      error === null ? Promise.resolve(data as TData) : Promise.reject(error),
    meta: {
      ...options.meta,
      invalidate: options.meta?.invalidate,
      reportErrors: false,
    },
  })
    // eslint-disable-next-line @typescript-eslint/no-unnecessary-type-assertion -- the compiler rejects the call without it
    .mutateAsync(variables as TVariables)
    .catch(() => undefined);
}

export function createMutationOptions<TData, TVariables = void>(data: TData) {
  const mutationFn = jest
    .fn<Promise<TData>, [TVariables]>()
    .mockResolvedValue(data);

  return {
    mutationKey: ["test-mutation"],
    mutationFn,
  };
}

export function createQueryOptions<TData>(data: TData) {
  const queryFn = jest.fn<Promise<TData>, []>().mockResolvedValue(data);

  return {
    queryKey: ["test-query"],
    queryFn,
  };
}

export const flushMicrotasks = () => Promise.resolve();

export function deepFreeze<T>(value: T): T {
  if (typeof value === "object" && value !== null) {
    // eslint-disable-next-line no-restricted-properties -- a deep freeze visits every value; the keys do not matter
    for (const child of Object.values(value)) deepFreeze(child);
    Object.freeze(value);
  }
  return value;
}

/**
 * The zoeken service with the retries of its search switched off: a dropped
 * connection is retried 3 times over 7 seconds, which a spec does not wait for.
 */
export function provideZoekenServiceWithoutRetries(): Provider {
  return {
    provide: ZoekenService,
    useFactory: () => {
      const zoekenService = new ZoekenService();
      const list = zoekenService.list.bind(zoekenService);
      zoekenService.list = (body) => ({ ...list(body), retry: false });
      return zoekenService;
    },
  };
}

export function provideReloadPageStub(): Provider {
  return { provide: RELOAD_PAGE, useFactory: () => jest.fn() };
}

type ZoekParameters = GeneratedType<"RestZoekParameters">;

export type WerklijstColumnFilter =
  | {
      column: string;
      kind: "tekst";
      veld: keyof NonNullable<ZoekParameters["zoeken"]>;
    }
  | {
      column: string;
      kind: "facet";
      veld: keyof NonNullable<ZoekParameters["filters"]>;
    }
  | {
      column: string;
      kind: "datum";
      veld: keyof NonNullable<ZoekParameters["datums"]>;
    };

const FACET_OPTION = "fakeFacetOption";

/**
 * Renders a werklijst and drives one of its column filters the way a user does,
 * returning the search request that the filter caused.
 */
export async function searchThroughColumnFilter(
  component: Type<unknown>,
  filter: WerklijstColumnFilter,
): Promise<ZoekParameters> {
  const werklijst = await renderWerklijst(component, [filter]);
  return werklijst.useFilter(filter);
}

/**
 * Sets a date in one column filter and erases it again, then searches through
 * another column filter, returning the search request of that last filter.
 */
export async function searchAfterErasingTheOnlyDate(
  component: Type<unknown>,
  datumFilter: WerklijstColumnFilter & { kind: "datum" },
  otherFilter: WerklijstColumnFilter,
): Promise<ZoekParameters> {
  const werklijst = await renderWerklijst(component, [
    datumFilter,
    otherFilter,
  ]);
  await werklijst.eraseTheOnlyDate(datumFilter);
  return werklijst.useFilter(otherFilter);
}

async function renderWerklijst(
  component: Type<unknown>,
  usedFilters: WerklijstColumnFilter[],
) {
  const user = userEvent.setup();
  const { fixture } = await render(component, {
    providers: [
      provideTranslateService(),
      provideRouter([]),
      {
        provide: ActivatedRoute,
        useValue: fromPartial<ActivatedRoute>({
          data: of({
            tabelGegevens: {
              aantalPerPagina: 10,
              pageSizeOptions: [10, 25, 50],
              werklijstRechten: fromPartial<
                GeneratedType<"RestWerklijstRechten">
              >({}),
            },
          }),
        }),
      },
      provideHttpClient(withXhr(), withInterceptorsFromDi()),
      provideHttpClientTesting(),
      provideQueryClient(testQueryClient),
      provideZacDateAdapter(),
    ],
  });
  const httpTestingController = TestBed.inject(HttpTestingController);

  async function runEffects() {
    await sleep();
    fixture.detectChanges();
    await sleep();
  }

  function answerSearches() {
    const requests = httpTestingController.match("/rest/zoeken/list");
    const filters = Object.fromEntries(
      usedFilters
        .filter((filter) => filter.kind === "facet")
        .map(({ veld }) => [veld, [{ naam: FACET_OPTION, aantal: 1 }]]),
    );
    requests.forEach((request) =>
      request.flush({ totaal: 0, resultaten: [], filters }),
    );
    return requests;
  }

  function columnHeaderNames() {
    const [headerRow] = screen.getAllByRole("row");
    return within(headerRow)
      .getAllByRole("columnheader")
      .map((header) => header.textContent.trim());
  }

  async function showColumn(column: string) {
    if (columnHeaderNames().includes(column)) return;
    const columnPicker = screen.getByRole("button", {
      name: "actie.kolommen.wijzig",
    });
    await user.click(columnPicker);
    await user.click(
      within(screen.getByRole("listbox")).getByRole("option", { name: column }),
    );
    await user.click(columnPicker);
    fixture.detectChanges();
  }

  function filterCell(column: string) {
    const [, filterRow] = screen.getAllByRole("row");
    return within(filterRow).getAllByRole("columnheader")[
      columnHeaderNames().indexOf(column)
    ];
  }

  async function lastSearchBody() {
    await runEffects();
    const requests = answerSearches();
    return requests[requests.length - 1]?.request.body as ZoekParameters;
  }

  async function eraseTheOnlyDate(filter: WerklijstColumnFilter) {
    await showColumn(filter.column);
    const startInput = within(filterCell(filter.column)).getByPlaceholderText(
      "zoeken.filter.van",
    );
    await user.type(startInput, "01-01-2024");
    await user.tab();
    await lastSearchBody();
    await user.clear(startInput);
    await user.tab();
    await lastSearchBody();
  }

  async function useFilter(filter: WerklijstColumnFilter) {
    await showColumn(filter.column);
    await driveFilter(filter);
    return lastSearchBody();
  }

  async function driveFilter(filter: WerklijstColumnFilter) {
    const cell = filterCell(filter.column);
    switch (filter.kind) {
      case "tekst":
        await user.type(within(cell).getByRole("textbox"), "fakeTekst");
        await user.tab();
        break;
      case "facet":
        await user.click(within(cell).getByRole("combobox"));
        await user.click(
          required(screen.getAllByRole("option").at(-1), "last option"),
        );
        break;
      case "datum":
        await user.type(
          within(cell).getByPlaceholderText("zoeken.filter.van"),
          "01-01-2024",
        );
        await user.type(
          within(cell).getByPlaceholderText("zoeken.filter.tot-en-met"),
          "31-01-2024",
        );
        await user.tab();
        break;
    }
  }

  await runEffects();
  answerSearches();
  await runEffects();
  fixture.detectChanges();

  return { useFilter, eraseTheOnlyDate };
}

/** The part of the search request that a column filter is expected to set. */
export function expectedSearchFor(filter: WerklijstColumnFilter) {
  switch (filter.kind) {
    case "tekst":
      return { zoeken: { [filter.veld]: "fakeTekst" } };
    case "facet":
      return {
        filters: {
          [filter.veld]: { values: [FACET_OPTION], inverse: false },
        },
      };
    case "datum":
      return {
        datums: {
          [filter.veld]: {
            from: "2024-01-01",
            through: "2024-01-31",
          },
        },
      };
  }
}

/**
 * Hands a screen event to `ScreenEventSync`, as the websocket does, so that a spec shows how a screen follows it
 * through `SCREEN_EVENT_MAP`.
 */
export function receiveScreenEvent(
  objectType: GeneratedType<"ScreenEventType">,
  resource: string,
  options: { detail?: string | null; byYou?: boolean } = {},
) {
  return TestBed.inject(ScreenEventSync).apply({
    opcode: "UPDATED",
    objectType,
    objectId: { resource, detail: options.detail ?? null },
    timestamp: 0,
    byYou: options.byYou,
  });
}

/**
 * Opens the websocket again after a lost connection, so that a spec shows how a screen follows `ScreenEventSync`
 * reading every cached read again.
 */
export function reconnectWebsocket() {
  TestBed.inject(ScreenEventSync);
  TestBed.inject(WebsocketService).reconnected$.next();
}

/**
 * Drops a read that an earlier step of a spec cached, so that the spec starts as a first visit. Only specs drop a
 * read; the app follows changes through `INVALIDATION_MAP` and `SCREEN_EVENT_MAP`.
 */
export function forgetCachedRead(queryKey: QueryKey) {
  TestBed.inject(QueryClient).removeQueries({ queryKey });
}

/**
 * Empties the query client of a spec, so that the next step starts without cached reads. Only specs empty it; the
 * app follows changes through `INVALIDATION_MAP` and `SCREEN_EVENT_MAP`.
 */
export function clearQueryClient(queryClient: QueryClient = testQueryClient) {
  queryClient.clear();
}

/**
 * Sets the default options of the query client of a spec, such as retries, and returns a function that restores
 * the earlier ones.
 */
export function useQueryClientDefaults(
  options: Parameters<QueryClient["setDefaultOptions"]>[0],
  queryClient: QueryClient = testQueryClient,
) {
  const earlierOptions = queryClient.getDefaultOptions();
  queryClient.setDefaultOptions(options);
  return () => queryClient.setDefaultOptions(earlierOptions);
}

/**
 * A mutation for a dialog spec whose write stays pending until the spec calls
 * `finish` or `fail`, so the spec can check the dialog while it waits.
 */
export function injectPendingTestMutation<TVariables = void>() {
  let finish!: () => void;
  let fail!: (error: Error) => void;
  const response = new Promise<void>((resolve, reject) => {
    finish = resolve;
    fail = reject;
  });
  const mutationFn = jest.fn((_variables: TVariables) => response);
  const mutation = injectTestMutation({
    mutationFn,
    meta: { invalidate: undefined, reportErrors: false },
  });
  return { mutation, mutationFn, finish, fail };
}

/**
 * The component or directive around an element that a query found, for a setting or an output that the screen does not
 * show. Click the control that causes the output wherever there is one.
 */
export function ownerOf<Owner>(
  element: HTMLElement,
  owner: Type<Owner>,
): Owner {
  return required(getDebugNode(element), "debug node").injector.get(owner);
}

export function openedDialogData(open: jest.MockInstance<unknown, unknown[]>) {
  const [, config] = required(open.mock.lastCall, "dialog call") as [
    component: unknown,
    config: { data: unknown },
  ];
  return config.data;
}

/** For a value that the test itself guarantees, but its type does not. */
export function required<Value>(
  value: Value,
  name: string,
): NonNullable<Value> {
  if (value === null || value === undefined) {
    throw new Error(`Expected a value for "${name}"`);
  }
  return value;
}
