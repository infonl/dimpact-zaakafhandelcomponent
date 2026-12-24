/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import "@ngx-translate/core";

// `instant` with one key gives a text; the library types it as `any`
declare module "@ngx-translate/core" {
  // eslint-disable-next-line @typescript-eslint/consistent-type-definitions -- only an interface merges with the class
  interface TranslateService {
    instant(key: string, interpolateParams?: InterpolationParameters): string;
  }
}
