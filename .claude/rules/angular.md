---
paths:
  - "src/main/app/src/**/*.ts"
  - "src/main/app/src/**/*.html"
---

# Angular conventions

## Reuse existing TanStack Query definitions
Before writing a new `injectQuery`/`ensureQueryData` call, check whether the relevant service already exposes
a `queryOptions()`-based method for that endpoint (e.g. `SmartDocumentsService.getTemplatesMappingQuery`,
`InformatieObjectenService.listEnkelvoudigInformatieobjectenQuery`). Reuse it instead of inlining a new
`{ queryKey, queryFn }` object — duplicating the query key and fetch logic across components risks the keys
drifting out of sync (breaking the shared cache) and multiplies the places a bug must be fixed.
```ts
// Before
private readonly someQuery = injectQuery(() => ({
  queryKey: ["smartDocumentsTemplatesMapping", this.zaaktypeUuid],
  queryFn: () => lastValueFrom(this.smartDocumentsService.getTemplatesMapping(this.zaaktypeUuid)),
}));
// After
private readonly someQuery = injectQuery(() =>
  this.smartDocumentsService.getTemplatesMappingQuery(this.zaaktypeUuid),
);
```
If no shared method exists yet for the endpoint you need, add one to the relevant service using
`queryOptions()` from `@tanstack/angular-query-experimental`, so future callers can reuse it too.

## Use the TanStack Query API directly
Read with `injectQuery`, write with `injectMutation`, both from `@tanstack/angular-query-experimental` (ADR 0027).
A one-time read, in a resolver or a Form.io callback, uses `queryClient.query`. The `MutationCache` opens the error
dialog, runs the effects of the service and applies the rule of `INVALIDATION_MAP` for every write.
- Snackbars, navigation and other platform calls (`window.open`, opening a notification) that follow a write belong in
  the service: add them with `ZacQueryClient.withEffects(options, { onSuccess, onSettled })`. Pass the data they need
  in the variables.
- The callbacks of a component only manage the state of that component, such as closing its dialog:
  `injectMutation(() => ({ ...this.service.save(), onSuccess: () => this.dialogRef.close(true) }))`. Call
  `mutate(variables)` without callbacks.
- Do not set a loading state for a write: the global indicator follows `injectIsMutating`. Derive state such as
  `disableClose` from `mutation.isPending()`.
- Spread the original when you set `meta`: `meta: { ...options.meta, reportErrors: false }`.
- Data that differs per call, such as the row the user clicked, goes in the variables. Give the `ZacQueryClient` write a
  `toRequest` function, for example `PATCH(url, ({ uuid, reden }) => ({ parameters: { path: { uuid } }, body: { reden } }))`.
  Options that read a signal which you set just before `mutate` are stale: `injectMutation` applies new options in an
  effect.
- A dialog that runs a write gets the mutation as data: `dialogWrite(this.mutation, (reden: string) => ({ uuid, reden }))`
  from `shared/dialog/dialog-write.ts`. The dialog runs it with `injectDialogWrite`, which derives its loading state and
  `disableClose` from `mutation.isPending()` and closes the dialog once the write is done.

ESLint `zac/mutation-callbacks-own-component-state` enforces the callbacks, the `mutate` calls and the loading state
above outside specs.

## Invalidate the cache only through the two maps
What a write changes goes in its rule in `INVALIDATION_MAP` (ADR 0020); what a change by someone else changes goes in
the rule of its event in `SCREEN_EVENT_MAP` (ADR 0023). Do not call `invalidateQueries`, `refetch()` or the like in a
service, component or spec, do not poll, and do not set a `staleTime` or `gcTime` of 0: every read stays cached and
the maps keep it current. A request with a side effect on the server is a mutation, also when the endpoint only returns
data. A retry button reads under a key of its own. ESLint `zac/cache-invalidation-only-in-maps` enforces this and
rejects disable comments for it.

## Give every `GET` path a `READ_POLICY` entry
`READ_POLICY` in `shared/http/read-policy.ts` says for every `GET` path of the API how its cached read follows a change
on the server, so a new `GET` endpoint does not compile until it has an entry. Choose one:
- `events`: the screen event types whose rule in `SCREEN_EVENT_MAP` reads it again; a spec checks that those rules
  exist.
- `static`: it changes only with a deployment, so the cache never goes stale.
- `external`: another system owns it and sends ZAC no notifications, so it follows the `staleTime` of the read.
- `notCached`: the frontend does not read it through the query cache, for example an admin endpoint or a download.

Give the reason of `static`, `external` and `notCached` with one of the shared constants in that file, or add one.

## Look up an i18n key built at runtime through `toI18nKey`
When you build a key from a prefix and an enum value, field name or external value, pass it through
`toI18nKey` or the `i18nKey` pipe before you translate it: `{{ "taak.status." + taak.status | i18nKey | translate }}`.
