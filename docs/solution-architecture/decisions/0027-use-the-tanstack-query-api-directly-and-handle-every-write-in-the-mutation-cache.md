---
status: superseded
superseded-by: 0042
date: 2026-12-01
decision-makers: Team Genève
tags: [frontend, caching, tanstack-query]
---

# Use the TanStack Query API directly and handle every write in the mutation cache

## Context and Problem Statement

The frontend had its own layer on top of TanStack Query: `runQuery` and `runMutation` ran reads and writes as RxJS
observables outside an injection context, a wrapper around `injectMutation` merged the callbacks of the component into
those of the service, and `mergeMutationOptions` with `runLast` kept the invalidation of
[ADR 0020](0020-declare-what-each-write-invalidates-in-one-exhaustive-map.md) the last `onSuccess` step. The wrapper
existed because `ZacQueryClient` put the error dialog and the invalidation in the `onError` and `onSuccess` of every
mutation, so a component that set its own callback removed them. A reader of a component had to know these helpers,
and TanStack 5.105 deprecates `fetchQuery`, `ensureQueryData` and `prefetchQuery`.
[PZ-13398](https://dimpact.atlassian.net/browse/PZ-13398).

## Decision Drivers

* A component reads like the TanStack Query documentation, without project helpers.
* A component cannot remove the error dialog, the invalidation or the effects of a service by accident.
* What follows a write, such as a snackbar or leaving the page, is defined as close to the write as possible: in the
  service.
* No deprecated TanStack API.

## Considered Options

* Handle every write in the `MutationCache` of the query client, and use the TanStack API directly
* Keep the helpers and only replace the deprecated calls

## Decision Outcome

Chosen option: "Handle every write in the `MutationCache` of the query client, and use the TanStack API directly",
because it is the only option that removes the helpers.

* The `MutationCache` of the query client opens the error dialog for a failed write, unless the mutation has
  `meta: { reportErrors: false }`.
  It reports only a response of the server; it logs any other error to the console.
* `ZacQueryClient` puts the rule of `INVALIDATION_MAP` in `meta.invalidate` of the mutation. The `onSettled` of the
  `MutationCache` applies it. It runs after the `onSuccess` of the mutation and before the callbacks given to `mutate`.
  The rule itself is unchanged.
* The mutation options of `ZacQueryClient` have no callbacks. A service adds its effects, such as a snackbar, caching
  the response or leaving the page, with `ZacQueryClient.withEffects`, which puts them in `meta.onSuccess` and
  `meta.onSettled`. The `MutationCache` runs `meta.onSuccess` before the `onSuccess` of the mutation, and the
  invalidation and `meta.onSettled` after it.
* `invalidate` is a required key of the mutation `meta`, so a `meta` written by hand that does not spread the original
  does not compile.
* A component uses `injectQuery` and `injectMutation` from `@tanstack/angular-query-experimental`. It gives
  `injectMutation` its own reactions, such as closing a dialog, and calls `mutate(variables)` without callbacks.
* The global loading indicator follows `injectIsMutating`, so a component does not set a loading state for a write.
  State such as `disableClose` of a dialog follows `isPending` of the mutation.
* A dialog that runs a write gets the caller's mutation with `dialogWrite(mutation, inputToVariables)`. The dialog
  derives its loading state and `disableClose` from `isPending` of that mutation.
* A one-time read, for example in a resolver or a Form.io callback, uses `queryClient.query`.

### Consequences

* Good, because the components contain only TanStack API.
* Good, because a component cannot remove the error dialog, the invalidation or the effects of the service.
* Bad, because `meta.onSuccess` and `meta.onSettled` are untyped in the `meta`; only `withEffects` types them.
* Bad, because the callbacks of a mutation also run after its component is destroyed, and TanStack runs them inside
  the write: a callback that throws turns a write that the server accepted into a failure. The `MutationCache` keeps
  the response, so the invalidation and `meta.onSettled` still treat the write as the success it was.

### Confirmation

`run-query.ts`, `run-mutation.ts`, `inject-mutation.ts` and `merge-mutation-options.ts` are deleted. ESLint
`no-restricted-imports` rejects an import of them, and `no-restricted-properties` rejects the deprecated TanStack
calls `fetchQuery`, `prefetchQuery` and `ensureQueryData`, and `getMutationCache`. ESLint
`zac/mutation-callbacks-own-component-state` rejects a snackbar, navigation, download, `window.open`, error report or
loading state in a callback of `injectMutation`, callbacks given to `mutate` or `mutateAsync`, a `then`, `catch` or
`finally` on `mutateAsync`, and a callback in the options of a write in a service.

## Pros and Cons of the Options

### Handle every write in the `MutationCache` of the query client, and use the TanStack API directly

* Good, because it removes four helpers and their specs.
* Bad, because every caller of `runQuery`, `runMutation` and the wrapper changes.

### Keep the helpers and only replace the deprecated calls

* Good, because it is a small change.
* Bad, because the helpers stay.

## More Information

* [ADR 0020](0020-declare-what-each-write-invalidates-in-one-exhaustive-map.md) stays in force: every write still has
  one rule in `INVALIDATION_MAP`. This ADR changes only where the rule is applied: no longer as the last `onSuccess`
  step of the options of `ZacQueryClient`, but in the `onSettled` of the `MutationCache`, which runs after the
  `onSuccess` of the mutation.
* [TanStack Query: mutation side effects](https://tanstack.com/query/latest/docs/framework/angular/guides/mutations#mutation-side-effects)
