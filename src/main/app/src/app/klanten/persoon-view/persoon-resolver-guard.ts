/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Service } from "@angular/core";
import { CanMatch, Route, UrlSegment } from "@angular/router";

@Service()
export class PersoonResolverGuard implements CanMatch {
  private readonly uuidRegex =
    /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i; //allowing UUID version (v1–v8)

  canMatch(_route: Route, segments: UrlSegment[]): boolean {
    const temporaryPersonId = segments[0]?.path;
    return !!temporaryPersonId && this.isValidUuid(temporaryPersonId);
  }

  private isValidUuid(value: string): boolean {
    return this.uuidRegex.test(value);
  }
}
