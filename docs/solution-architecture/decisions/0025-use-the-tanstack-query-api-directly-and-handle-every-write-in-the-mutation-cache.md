---
status: proposed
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
* A component cannot remove the error dialog or the invalidation of a write by accident.
* No deprecated TanStack API.

## Considered Options

* Handle every write in the `MutationCache` of the query client, and use the TanStack API directly
* Keep the helpers and only replace the deprecated calls

## Decision Outcome

Chosen option: "Handle every write in the `MutationCache` of the query client, and use the TanStack API directly",
because it is the only option that removes the helpers.

* The `MutationCache` of the query client opens the error dialog for a failed write, unless the mutation has
  `meta: { reportErrors: false }`.
* `ZacQueryClient` puts the rule of `INVALIDATION_MAP` in `meta.invalidate` of the mutation. The `onSettled` of the
  `MutationCache` applies it. It runs after the `onSuccess` of the mutation and before the callbacks given to `mutate`.
  The rule itself is unchanged.
* The mutation options of `ZacQueryClient` have no callbacks. A service may add callbacks with
  `mutationOptions({ ...options, onSuccess })`.
* A component uses `injectQuery` and `injectMutation` from `@tanstack/angular-query-experimental`. It reacts to a write
  with the callbacks of `mutate(variables, { onSuccess, onError, onSettled })`, which never replace those of the
  service.
* A dialog that runs a write gets a function that returns the `Promise` of `mutateAsync` of the caller's mutation.
* A one-time read, for example in a resolver or a Form.io callback, uses `queryClient.query`.

### Consequences

* Good, because the components and services contain only TanStack API.
* Good, because a component cannot remove the error dialog or the invalidation of a write.
* Bad, because the callbacks of `mutate` run after the invalidation has started. A rule with `awaitRefresh` makes them
  wait until the reads are done.
* Bad, because the callbacks of `mutate` do not run when the component is destroyed before the write is done.
* Bad, because a component that spreads the options of a service and sets `onSuccess` itself still removes the
  `onSuccess` of the service. The compiler does not prevent this.

### Confirmation

`run-query.ts`, `run-mutation.ts`, `inject-mutation.ts` and `merge-mutation-options.ts` are deleted. ESLint
`no-restricted-imports` rejects an import of them, and `@typescript-eslint/no-deprecated` rejects the deprecated
TanStack calls.

## Pros and Cons of the Options

### Handle every write in the `MutationCache` of the query client, and use the TanStack API directly

* Good, because it removes four helpers and their specs.
* Bad, because every caller of `runQuery`, `runMutation` and the wrapper changes.

### Keep the helpers and only replace the deprecated calls

* Good, because it is a small change.
* Bad, because the helpers stay.

## More Information

* [ADR 0020](0020-declare-what-each-write-invalidates-in-one-exhaustive-map.md) says that `ZacQueryClient` applies the
  rule as the last `onSuccess` step. This ADR changes where the rule is applied, not the map.
* [TanStack Query: mutation side effects](https://tanstack.com/query/latest/docs/framework/angular/guides/mutations#mutation-side-effects)
