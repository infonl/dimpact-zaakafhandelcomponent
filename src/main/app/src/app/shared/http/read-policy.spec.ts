/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { GeneratedType } from "../utils/generated-types";
import { READ_POLICY, type ReadPolicy } from "./read-policy";
import { SCREEN_EVENT_MAP } from "./screen-event-map";

type EventType = GeneratedType<"ScreenEventType">;
type Targets = (context: unknown) => readonly unknown[][];

const ZOEK_OBJECT_TYPES: GeneratedType<"ZoekObjectType">[] = [
  "ZAAK",
  "TAAK",
  "DOCUMENT",
];

/** The id of a search index event is an object type; the detail of another event may be absent or present. */
const contexts = (objectType: EventType) =>
  objectType === "ZOEKINDEX"
    ? ZOEK_OBJECT_TYPES.map((id) => ({ id, detail: null }))
    : [
        { id: "fakeId", detail: null },
        { id: "fakeId", detail: "fakeDetail" },
      ];

function eventsByReadPath() {
  const events = new Map<string, Set<EventType>>();
  for (const [objectType, rule] of Object.entries(SCREEN_EVENT_MAP) as [
    EventType,
    { refresh?: Targets; markStale?: Targets },
  ][]) {
    for (const context of contexts(objectType)) {
      for (const [path] of [
        ...(rule.refresh?.(context) ?? []),
        ...(rule.markStale?.(context) ?? []),
      ]) {
        const eventsOfPath = events.get(path as string) ?? new Set();
        events.set(path as string, eventsOfPath.add(objectType));
      }
    }
  }
  return events;
}

const policies = Object.entries(READ_POLICY) as [string, ReadPolicy][];

function reasonOf(policy: ReadPolicy) {
  if ("static" in policy) return policy.static;
  if ("external" in policy) return policy.external;
  if ("notCached" in policy) return policy.notCached;
  return undefined;
}

function sourceFiles(directory: string): string[] {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const path = join(directory, entry.name);
    if (entry.isDirectory()) return sourceFiles(path);
    return entry.name.endsWith(".ts") && !entry.name.endsWith(".spec.ts")
      ? [path]
      : [];
  });
}

function pathsReadThroughTheCache() {
  const literalRead = /\.GET\(\s*["'`](\/rest\/[^"'`]+)["'`]/g;
  const pathConstant = /["'`](\/rest\/[^"'`]+)["'`]\s+as const/g;
  return new Set(
    sourceFiles(join(__dirname, "../..")).flatMap((file) => {
      const source = readFileSync(file, "utf-8");
      return [
        ...source.matchAll(literalRead),
        ...source.matchAll(pathConstant),
      ].map(([, path]) => path);
    }),
  );
}

describe("READ_POLICY", () => {
  it("names for every read exactly the screen events whose rule reads it again", () => {
    const expected = Object.fromEntries(
      [...eventsByReadPath()]
        .filter(([path]) => path in READ_POLICY)
        .map(([path, events]) => [path, [...events].sort()]),
    );

    const declared = Object.fromEntries(
      policies.flatMap(([path, policy]) =>
        "events" in policy ? [[path, [...policy.events].sort()]] : [],
      ),
    );

    expect(declared).toEqual(expected);
  });

  it("gives a reason for every read that no screen event reads again", () => {
    const withoutReason = policies.filter(
      ([, policy]) => !("events" in policy) && !reasonOf(policy)?.trim(),
    );

    expect(withoutReason).toEqual([]);
  });

  it("marks no read as not cached that the frontend reads through the query cache", () => {
    const readThroughTheCache = pathsReadThroughTheCache();

    const wronglyNotCached = policies
      .filter(
        ([path, policy]) =>
          "notCached" in policy && readThroughTheCache.has(path),
      )
      .map(([path]) => path);

    expect(wronglyNotCached).toEqual([]);
  });

  it("finds the reads of the frontend in its source", () => {
    expect(pathsReadThroughTheCache()).toContain("/rest/zaken/zaak/{uuid}");
  });
});
