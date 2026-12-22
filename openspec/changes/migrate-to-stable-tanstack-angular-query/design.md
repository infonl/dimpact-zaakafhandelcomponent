## Context

The frontend reads and writes through TanStack Query: `injectQuery` and `injectMutation` in components, and one `QueryClient` from the `QUERY_CLIENT` token (`shared/http/query-client.ts`), provided in `app.config.ts` with devtools and persisted to `sessionStorage` with `persistQueryClient`. TanStack moved the Angular adapter out of experimental. The migration guide is at https://tanstack.com/query/latest/docs/framework/angular/guides/migrating-from-experimental. The stable package requires Angular 20.1 or newer and allows TypeScript ^5.8 or ^6. ZAC runs Angular 22.3.4 and TypeScript 6.0.3.

What the guide changes, and how much of it ZAC uses:

| Change in the stable adapter | ZAC usage |
|---|---|
| Package and `/devtools` import paths | 250 imports, 1 devtools import |
| `provideQueryClient`, `provideAngularQuery` removed | 76 files, 1 spec |
| `provideTanStackQuery` takes a factory and returns one `EnvironmentProviders` | `app.config.ts` and 27 spec files |
| `injectIsMutating` / `injectIsFetching` filters become a factory | toolbar, ontkoppelde-documenten-list |
| `{ injector }` option removed from `inject*` | none (the 3 `injector:` hits are Angular `afterNextRender`) |
| `injectQueryClient`, `throwOnError`, `injectQueries`, `Inject*Options` types | none |
| Direct `@tanstack/query-core` imports | none |
| Queries and mutations register with `PendingTasks` | 40 spec files call `whenStable()` |

## Goals / Non-Goals

**Goals:**
- One `@tanstack/query-core` in the lockfile, on the latest TanStack release, with all TanStack packages pinned to the same exact version.
- Renovate can bump the whole TanStack monorepo in one green PR again.
- No change for users.

**Non-Goals:**
- Moving persistence to `withPersistQueryClient` from `@tanstack/angular-query-persist-client`. That can be a follow-up.
- Using new adapter features such as `toResource` or reactive `injectQueries`.
- Rewriting specs that still pass.

## Decisions

### Run the TanStack schematic, then review its diff
`ng generate @tanstack/angular-query:migrate-from-experimental --unsafe-wrap-client-references` rewrites the imports and dependencies, renames the providers and turns client arguments into factories. First do a `--dry-run`. The dry run found 107 client references. 106 are `QueryClient` instances (`testQueryClient`, `new QueryClient(…)`, `createZacQueryClient(…)`), so the flag wraps them correctly. The one exception is the `QUERY_CLIENT` token in `app.config.ts`, which is fixed by hand (see below). Do not use `--migrate-query-core-imports`: ZAC has no direct core imports. Alternative: a hand-written sed over the imports. Rejected, because the schematic also catches the provider and factory changes and reports what it cannot migrate.

The schematic does not migrate the `declare module "@tanstack/angular-query-experimental"` augmentation of `Register` in `shared/http/query-client.ts`, which types `meta` as `ZacMeta`. It moves to `@tanstack/angular-query` by hand. Without it, the `meta` typing silently disappears.

### Provide the client from its token
`app.config.ts` becomes `provideTanStackQuery(() => inject(QUERY_CLIENT), withDevtools(…))`. The `withDevtools` callback uses no `deps`, so it stays as it is, with the import moved to `@tanstack/angular-query-devtools`.

### One test provider in the test helpers
The schematic turns `provideQueryClient(testQueryClient)` into `provideTanStackQuery(() => testQueryClient)` in `test-helpers.ts`, `setupJest.ts`, the test fixtures and the specs. Unlike `provideQueryClient`, `provideTanStackQuery` mounts the client (focus and online managers) and unmounts it when the injector is destroyed. If a spec depends on the unmounted behaviour, fix that spec rather than adding a bare `useFactory` provider: the guide warns that a bare provider skips mounting.

### Keep `persistQueryClient`
Bump only the two persister packages. The `provideEnvironmentInitializer` with `persistQueryClient` keeps working with a `QueryClient` from the same core. This keeps the change mechanical. The user chose this.

### Supersede ADR 0027
ADR 0027 says that components use `injectQuery` and `injectMutation` "from `@tanstack/angular-query-experimental`". The ADR rules forbid changing the body of an accepted ADR. A new ADR (next free number, `supersedes: 0027`) restates the decision of 0027 with `@tanstack/angular-query`, and gives the deprecation of the experimental package as its context. In 0027, only `status: superseded` and `superseded-by` change, plus its row in the index. The user chose this over leaving 0027 as it is.

### Pin exact versions
All four TanStack packages go to exactly 5.108.9 (no `^`), as the project requires.

## Risks / Trade-offs

- **[`whenStable()` now waits for queries and mutations]** → Specs that await stability while a mocked request stays open can hang or time out. Mitigation: run the full Jest suite with `ng test`, and fix each hanging spec by resolving the request before `whenStable()`, as the guide describes.
- **[Mounting in tests]** → `provideTanStackQuery` in specs mounts the focus and online managers, which can trigger refetches in jsdom. The shared `testQueryClient` in `setupJest.ts` turns off only `retry`, not `refetchOnWindowFocus` or `refetchOnReconnect`. Mitigation: if the first full run shows extra requests, turn those two off in `testQueryClient`.
- **[Behaviour changes without compile errors]** → Signal updates no longer enter NgZone, `injectMutationState` selections are no longer deep-compared, and `data()` can return cached data for a new key immediately. Mitigation: a runtime check of the werkvoorraad screens (which use `injectMutationState`), the global loading indicator (`injectIsMutating`/`injectIsFetching`) and a zaak/taak view, in the local stack.
- **[Large diff]** → 250 import changes hide the few real changes. Mitigation: put the schematic run in its own commit and the hand fixes in separate commits, so a reviewer can read them apart.

## Migration Plan

One PR. No backend or data migration. The persisted cache key and `PERSISTED_READS_VERSION` stay the same, because the shape of the cache does not change. Rollback: revert the PR.

## Open Questions

- Jira ticket number (PZ-13854).
