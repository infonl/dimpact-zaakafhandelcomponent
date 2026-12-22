---
status: accepted
date: 2026-12-22
decision-makers: Team Genève
tags: [frontend, caching, tanstack-query]
supersedes: 0027
---

# Use the TanStack Query API of the stable Angular adapter directly and handle every write in the mutation cache

## Context and Problem Statement

[ADR 0027](0027-use-the-tanstack-query-api-directly-and-handle-every-write-in-the-mutation-cache.md) lets components
and services use the TanStack Query API without project helpers, and handles every write in the `MutationCache`. It
names `@tanstack/angular-query-experimental` as the package that provides `injectQuery` and `injectMutation`. TanStack
deprecated that package: its last release is 5.107.2, and the Angular adapter continues as `@tanstack/angular-query`,
with the devtools in `@tanstack/angular-query-devtools`. The other TanStack packages kept releasing, so the frontend
could not take a TanStack update without two versions of `@tanstack/query-core` in one build.
[PZ-13854](https://dimpact.atlassian.net/browse/PZ-13854).

## Decision Drivers

* The decision drivers of ADR 0027 still apply: a component reads like the TanStack Query documentation, cannot remove
  the error dialog, the invalidation or the effects of a service by accident, and uses no deprecated TanStack API.
* All TanStack packages share one version of `@tanstack/query-core`, so Renovate can update them together.

## Considered Options

* Keep the decision of ADR 0027 on `@tanstack/angular-query`
* Keep the decision of ADR 0027 on `@tanstack/angular-query-experimental` 5.107.2

## Decision Outcome

Chosen option: "Keep the decision of ADR 0027 on `@tanstack/angular-query`", because the experimental package receives
no updates.

* The `MutationCache` of the query client opens the error dialog for a failed write, unless the mutation has
  `meta: { reportErrors: false }`.
  It reports only a response of the server; it logs any other error to the console.
* `ZacQueryClient` puts the rule of `INVALIDATION_MAP` in `meta.invalidate` of the mutation. The `onSettled` of the
  `MutationCache` applies it. It runs after the `onSuccess` of the mutation and before the callbacks given to `mutate`.
* The mutation options of `ZacQueryClient` have no callbacks. A service adds its effects, such as a snackbar, caching
  the response or leaving the page, with `ZacQueryClient.withEffects`, which puts them in `meta.onSuccess` and
  `meta.onSettled`. The `MutationCache` runs `meta.onSuccess` before the `onSuccess` of the mutation, and the
  invalidation and `meta.onSettled` after it.
* `invalidate` is a required key of the mutation `meta`, so a `meta` written by hand that does not spread the original
  does not compile.
* A component uses `injectQuery` and `injectMutation` from `@tanstack/angular-query`. It gives `injectMutation` its own
  reactions, such as closing a dialog, and calls `mutate(variables)` without callbacks.
* The global loading indicator follows `injectIsMutating`, so a component does not set a loading state for a write.
  State such as `disableClose` of a dialog follows `isPending` of the mutation.
* A dialog that runs a write gets the caller's mutation with `dialogWrite(mutation, inputToVariables)`. The dialog
  derives its loading state and `disableClose` from `isPending` of that mutation.
* A one-time read, for example in a resolver or a Form.io callback, uses `queryClient.query`.
* The application and the specs provide the query client with `provideTanStackQuery` and a factory, such as
  `provideTanStackQuery(() => inject(QUERY_CLIENT))`.

### Consequences

* Good, because the components contain only TanStack API.
* Good, because a component cannot remove the error dialog, the invalidation or the effects of the service.
* Good, because the frontend can take TanStack updates again.
* Bad, because `meta.onSuccess` and `meta.onSettled` are untyped in the `meta`; only `withEffects` types them.
* Bad, because the callbacks of a mutation also run after its component is destroyed, and TanStack runs them inside
  the write: a callback that throws turns a write that the server accepted into a failure. The `MutationCache` keeps
  the response, so the invalidation and `meta.onSettled` still treat the write as the success it was.
* Bad, because the stable adapter registers queries and mutations with Angular `PendingTasks`, so `whenStable()` in a
  spec waits for them.

### Confirmation

The ESLint rules of ADR 0027 still apply: `no-restricted-imports`, `no-restricted-properties` and
`zac/mutation-callbacks-own-component-state`. `@tanstack/angular-query-experimental` is not a dependency in
`package.json`, so an import of it does not compile.

## Pros and Cons of the Options

### Keep the decision of ADR 0027 on `@tanstack/angular-query`

* Good, because the frontend stays on a maintained package.
* Bad, because every import of the adapter changes, and the specs provide the query client with a factory.

### Keep the decision of ADR 0027 on `@tanstack/angular-query-experimental` 5.107.2

* Good, because no code changes.
* Bad, because the frontend can no longer update TanStack.

## More Information

* [TanStack Query: migrating from experimental](https://tanstack.com/query/latest/docs/framework/angular/guides/migrating-from-experimental)
* [ADR 0020](0020-declare-what-each-write-invalidates-in-one-exhaustive-map.md) stays in force: every write has one rule
  in `INVALIDATION_MAP`.
* [TanStack Query: mutation side effects](https://tanstack.com/query/latest/docs/framework/angular/guides/mutations#mutation-side-effects)
