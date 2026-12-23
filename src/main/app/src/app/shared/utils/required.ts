/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

/** For a value that a validator or an earlier step guarantees, but its type does not. */
export function required<Value>(
  value: Value,
  name: string,
): NonNullable<Value> {
  if (value === null || value === undefined) {
    throw new Error(`Expected a value for "${name}"`);
  }
  return value;
}
