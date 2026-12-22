/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Pipe, PipeTransform } from "@angular/core";

@Pipe({
  name: "zacEmpty",
  standalone: true,
})
export class EmptyPipe implements PipeTransform {
  private readonly EMPTY_STRING = "-";

  transform(value: unknown, property?: string) {
    if (!value) return this.EMPTY_STRING;

    if (property && value instanceof Object) {
      if (property in value) {
        const objectValue = (
          value as Record<string, { length?: number } | undefined>
        )[property];
        if (!objectValue) return this.EMPTY_STRING;
        return objectValue.length ? String(objectValue) : this.EMPTY_STRING;
      }
      return this.EMPTY_STRING;
    }

    if (!String(value)) return this.EMPTY_STRING;

    return String(value);
  }
}
