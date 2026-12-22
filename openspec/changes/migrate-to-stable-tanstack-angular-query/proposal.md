## Why

PZ-13854: TanStack deprecated `@tanstack/angular-query-experimental`. Its last release is 5.107.2, and the Angular adapter now ships as `@tanstack/angular-query`, with the devtools in `@tanstack/angular-query-devtools`. The other TanStack packages kept releasing (5.108.x), so Renovate can only bump the persisters. Renovate PR #8406 did exactly that, which put two copies of `@tanstack/query-core` in the tree (5.107.2 for the adapter, 5.108.9 for the persisters), and CI went red from the build onwards. Until the frontend moves to the stable adapter, it cannot take any TanStack update.

## What Changes

- Replace `@tanstack/angular-query-experimental` 5.107.2 with `@tanstack/angular-query` 5.108.9, and add `@tanstack/angular-query-devtools` 5.108.9.
- Bump `@tanstack/query-async-storage-persister` and `@tanstack/query-persist-client-core` to 5.108.9 in the same change, so the lockfile holds one `@tanstack/query-core`. Persistence stays on `persistQueryClient`.
- Change every import of the experimental package (250 imports) and its `/devtools` entry point.
- Adapt the code to the APIs that the stable adapter removed or changed:
  - `provideQueryClient` (76 files, mostly specs and test helpers) and `provideAngularQuery` (1 spec) are removed. Use `provideTanStackQuery` instead.
  - `provideTanStackQuery` takes a factory, no longer a client or token: `provideTanStackQuery(() => inject(QUERY_CLIENT), …)`.
  - `injectIsMutating` and `injectIsFetching` with filters take a factory (2 components).
- A new ADR supersedes ADR 0027. It restates 0027 with `@tanstack/angular-query`. In 0027, only the status changes.
- `.claude/rules/angular.md` names the new package.
- Close Renovate PR #8406, because this change includes it.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

None. Users see no change: screens read, write and refresh data as before, and the cache survives a page reload as before.

## Impact

- **Frontend**: `src/main/app/package.json`, `package-lock.json`, `src/app/app.config.ts`, `setupJest.ts`, `src/test-helpers.ts`, the test fixtures, and every component, service and spec that imports the adapter.
- **Tests**: the stable adapter registers queries and mutations with Angular `PendingTasks`, so `whenStable()` now waits for them (40 spec files call it). Specs that break on this get fixed.
- **Docs**: a new ADR, plus the status of ADR 0027 and its row in the ADR index, and `.claude/rules/angular.md`.
- **Renovate**: no rule change. `config:best-practices` groups the TanStack monorepo, which now includes the stable adapter.
- **Backend, database, Solr, OPA, Helm charts**: no change.
