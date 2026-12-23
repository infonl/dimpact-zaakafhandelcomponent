/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { required } from "./required";

describe(required.name, () => {
  it.each(["fakeValue", "", 0, false])("returns the value %p", (value) => {
    expect(required(value, "fakeName")).toBe(value);
  });

  it.each([null, undefined])("names the value that is %p", (value) => {
    expect(() => required(value, "fakeName")).toThrow(
      'Expected a value for "fakeName"',
    );
  });
});
