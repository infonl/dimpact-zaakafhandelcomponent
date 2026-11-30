/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import type { QueryClient } from "@tanstack/angular-query-experimental";
import { read } from "./invalidation";

/**
 * The logged-in user persists in session storage, so that a reload does not wait for it. The app
 * drops that copy when it starts, so that it reads the user again with its current roles. This
 * resets the session, it does not follow a change: changes go through `INVALIDATION_MAP` and
 * `SCREEN_EVENT_MAP`.
 */
export function forgetPersistedLoggedInUser(queryClient: QueryClient) {
  queryClient.removeQueries({ queryKey: read("/rest/identity/loggedInUser") });
}
