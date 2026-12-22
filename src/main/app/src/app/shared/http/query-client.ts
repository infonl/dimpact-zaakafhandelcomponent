/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { inject, InjectionToken } from "@angular/core";
import {
  MutationCache,
  notifyManager,
  QueryCache,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import {
  FoutAfhandelingService,
  isLoggedOut,
} from "../../fout-afhandeling/fout-afhandeling.service";

export type ZacMeta = {
  /**
   * `false` for a request that reports its own failure. The blocking dialog
   * then does not appear, and the caller is on the hook for telling the user
   * what went wrong. Defaults to reporting.
   */
  reportErrors?: boolean;
  /**
   * `true` for a read that the user is waiting on each time it runs, such as a
   * re-read after a save. A failed refetch of such a read opens the dialog,
   * even when a cached copy is still on screen.
   */
  reportFailedRefetch?: boolean;
};

export type MutationOutcome = {
  client: QueryClient;
  variables: unknown;
  response: unknown;
  error: unknown;
};

/**
 * Required, so that a `meta` written by hand cannot drop the rule of the write:
 * spread the `meta` of the options it extends.
 */
export type ZacMutationMeta = ZacMeta & {
  /**
   * Applies the rule of `INVALIDATION_MAP` for the write, once the write is
   * settled: after the `onSuccess` or `onError` of the mutation, so also after
   * a failure for a rule that invalidates then too.
   */
  invalidate: ((outcome: MutationOutcome) => unknown) | undefined;
  /**
   * What the service does after a write that succeeds, such as a snackbar or
   * caching the response. It runs before the `onSuccess` of the mutation, so a
   * component can set its own `onSuccess` without removing it.
   * Set it through `ZacQueryClient.withEffects`, which types it.
   */
  onSuccess?: (response: unknown, variables: unknown) => unknown;
  /** What the service does once a write is settled, after its invalidation. */
  onSettled?: (
    response: unknown,
    error: unknown,
    variables: unknown,
  ) => unknown;
};

declare module "@tanstack/angular-query-experimental" {
  // eslint-disable-next-line @typescript-eslint/consistent-type-definitions -- only an interface can extend the Register of TanStack Query
  interface Register {
    queryMeta: ZacMeta;
    mutationMeta: ZacMutationMeta;
  }
}

/** @see ZacMeta.reportErrors */
export function reportsErrors(meta: ZacMeta | undefined) {
  return meta?.reportErrors !== false;
}

/**
 * Every read is reported from the cache, once a query has given up, not once
 * per retry. `createZacMutationCache` does the same for every write.
 *
 * Only a response is reported: anything else that fails a read, such as a
 * read that is cancelled, is not a failure the server gave.
 */
export function createZacQueryCache(
  foutAfhandelingService: () => FoutAfhandelingService,
) {
  return new QueryCache({
    onError: (error, query) => {
      if (!(error instanceof HttpErrorResponse)) return;
      if (!reportsErrors(query.meta)) return;

      if (
        query.state.data !== undefined &&
        !query.meta?.reportFailedRefetch &&
        !isLoggedOut(error)
      ) {
        console.error(error);
        return;
      }

      foutAfhandelingService().foutAfhandelen(error);
    },
  });
}

/**
 * Every write reports its failure, runs the effects of its service and
 * invalidates what it changed here, so a component can give `injectMutation`
 * its own callbacks without removing any of them.
 *
 * TanStack runs the cache's `onSuccess` before the mutation's own, and the
 * cache's `onSettled` after it, so the invalidation is the last step of a save.
 *
 * TanStack runs the callbacks inside the write, so a callback that throws
 * after the server accepted the write turns it into a failure. The server's
 * response is kept, so the write is still invalidated and settled as the
 * success it was.
 */
export function createZacMutationCache(
  foutAfhandelingService: () => FoutAfhandelingService,
) {
  const accepted = new WeakMap<object, { response: unknown }>();

  return new MutationCache({
    onError: (error, _variables, _onMutateResult, mutation) => {
      if (!(error instanceof HttpErrorResponse)) {
        console.error(error);
        return;
      }
      if (!reportsErrors(mutation.meta)) return;

      foutAfhandelingService().foutAfhandelen(error);
    },
    onSuccess: (response, variables, _onMutateResult, mutation) => {
      accepted.set(mutation, { response });
      return mutation.meta?.onSuccess?.(response, variables);
    },
    onSettled: async (
      response,
      error,
      variables,
      _onMutateResult,
      mutation,
      { client },
    ) => {
      const outcome = accepted.get(mutation)
        ? { response: accepted.get(mutation)?.response, error: null }
        : { response, error };
      accepted.delete(mutation);

      await mutation.meta?.invalidate?.({ client, variables, ...outcome });
      await mutation.meta?.onSettled?.(
        outcome.response,
        outcome.error,
        variables,
      );
    },
  });
}

export function createZacQueryClient(
  foutAfhandelingService: () => FoutAfhandelingService,
  config: Omit<
    ConstructorParameters<typeof QueryClient>[0] & object,
    "queryCache" | "mutationCache"
  > = {},
) {
  // TanStack's default setTimeout scheduler sets isPending of a mutation one macrotask after mutate(), so a
  // second click arrives while the button is still enabled. A microtask lands before the next click.
  notifyManager.setScheduler(queueMicrotask);

  return new QueryClient({
    ...config,
    queryCache: createZacQueryCache(foutAfhandelingService),
    mutationCache: createZacMutationCache(foutAfhandelingService),
  });
}

export const QUERY_CLIENT = new InjectionToken<QueryClient>("QUERY_CLIENT", {
  providedIn: "root",
  factory: () => {
    const foutAfhandelingService = inject(FoutAfhandelingService);
    return createZacQueryClient(() => foutAfhandelingService);
  },
});
