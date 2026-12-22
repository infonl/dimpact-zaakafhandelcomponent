## 1. Packages

- [x] 1.1 Install `@tanstack/angular-query` and `@tanstack/angular-query-devtools` at exactly 5.108.9
- [x] 1.2 Bump `@tanstack/query-async-storage-persister` and `@tanstack/query-persist-client-core` to exactly 5.108.9
- [x] 1.3 Check that `npm ls @tanstack/query-core` shows one version (5.108.9)

## 2. Schematic (own commit)

- [x] 2.1 `ng generate @tanstack/angular-query:migrate-from-experimental --dry-run` and review the report
- [x] 2.2 Run the schematic with `--unsafe-wrap-client-references` (106 of the 107 client references are `QueryClient` instances), without `--migrate-query-core-imports`
- [x] 2.3 Check that `@tanstack/angular-query-experimental` is gone from `package.json`, the lockfile and `src/`

## 3. Hand fixes (own commits)

- [x] 3.1 `app.config.ts`: `provideTanStackQuery(() => inject(QUERY_CLIENT), withDevtools(…))`, with `withDevtools` from `@tanstack/angular-query-devtools` (the schematic wraps the token wrongly as `() => QUERY_CLIENT`)
- [x] 3.2 Check that no `provideQueryClient`, `provideAngularQuery` or `provideTanStackQuery(<instance>)` is left in `src/` or `setupJest.ts`
- [x] 3.3 `shared/http/query-client.ts`: move the `declare module` augmentation of `Register` to `@tanstack/angular-query`, so `meta` stays typed as `ZacMeta`
- [x] 3.4 `toolbar.component.spec.ts:51`: check the `injectMutation` reference for a removed `injector` argument
- [x] 3.5 `injectIsMutating(() => ({ … }))` in `toolbar.component.ts` and `ontkoppelde-documenten-list.component.ts`
- [x] 3.6 Fix whatever else the schematic reported and did not migrate

## 4. Docs

- [x] 4.1 New ADR (next free number, `supersedes: 0027`) that restates 0027 with `@tanstack/angular-query`
- [x] 4.2 ADR 0027: only `status: superseded` and `superseded-by`. Update both rows in the ADR index
- [x] 4.3 `python3 scripts/adr/check-adrs.py --base origin/main`
- [x] 4.4 `.claude/rules/angular.md`: `@tanstack/angular-query` instead of the experimental package, and ADR 0042 instead of 0027 there and in the ESLint messages

## 5. Verify

- [x] 5.1 `npm ci` without peer dependency conflicts
- [x] 5.2 `tsc --project .`, `npm run lint` and the full Jest suite with `ng test` pass. Fix specs that hang on `whenStable()`
- [ ] 5.3 Runtime check in the local stack: global loading indicator, zaken and taken werkvoorraad (assign/vrijgeven), a zaak view and a taak view, devtools in dev mode
- [ ] 5.4 Reload the page: the persisted cache still restores
- [ ] 5.5 Production build: initial total close to `main`
- [ ] 5.6 Close Renovate PR #8406
