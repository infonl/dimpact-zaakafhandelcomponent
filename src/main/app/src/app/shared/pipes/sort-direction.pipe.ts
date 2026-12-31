/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Pipe, PipeTransform } from "@angular/core";
import { toSortDirection } from "../utils/sort-direction";

@Pipe({ name: "zacSortDirection" })
export class SortDirectionPipe implements PipeTransform {
  readonly transform = toSortDirection;
}
