/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import { InjectionToken } from "@angular/core";

export const EVENT_SOURCE_FACTORY = new InjectionToken<
  (url: string) => EventSource
>("EventSource", {
  providedIn: "root",
  factory: () => (url: string) => new EventSource(url),
});
