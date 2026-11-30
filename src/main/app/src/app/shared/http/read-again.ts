/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

/**
 * Reads a query again because the user asked for it: a search started again with the same
 * parameters, or a retry after an error. A change of data is not such a request: the cache follows
 * it through `INVALIDATION_MAP` and `SCREEN_EVENT_MAP` (ADR 0020 and ADR 0023).
 */
export function readAgainOnRequest(query: { refetch: () => Promise<unknown> }) {
  return query.refetch();
}
