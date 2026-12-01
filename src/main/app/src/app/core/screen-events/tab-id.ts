/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { InjectionToken } from "@angular/core";

/**
 * Identifies this browser tab to the server, so that the server does not send a tab the screen events of its
 * own changes and can tell the user's other tabs that a change was theirs.
 */
export const TAB_ID = new InjectionToken<string>("TAB_ID", {
  providedIn: "root",
  factory: () => crypto.randomUUID(),
});

export const CLIENT_ID_HEADER = "X-ZAC-Client-Id";
