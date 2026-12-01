/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import { TAB_ID } from "./tab-id";

describe("TAB_ID", () => {
  it("stays the same within one page load", () => {
    expect(TestBed.inject(TAB_ID)).toBe(TestBed.inject(TAB_ID));
  });

  it("is a UUID, which is what the server accepts", () => {
    expect(TestBed.inject(TAB_ID)).toMatch(
      /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/,
    );
  });
});
