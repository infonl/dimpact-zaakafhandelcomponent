# Linting strategy

TypeScript and Angular templates are checked with one configuration, run the same way locally
and in CI. There is no "changed files only" mode for them and no way to opt out of a check for
a single pull request: what fails on your machine fails in the pipeline, and the other way
round.

## What runs

| Check                       | Command                              | Configuration        |
| --------------------------- | ------------------------------------ | -------------------- |
| ESLint                      | `npm run lint` (in `src/main/app`)   | `eslint.config.js`   |
| Stylelint                   | `npm run lint` (in `src/main/app`)   | `.stylelintrc.js`    |
| Templates in specs          | `npm run lint` (in `src/main/app`)   | `tsconfig.spec.json` |
| TypeScript + templates      | `npm run build` (in `src/main/app`)  | `tsconfig.app.json`  |
| TypeScript in specs         | `npm test` (in `src/main/app`)       | `tsconfig.spec.json` |

`./gradlew build` runs all of these, so the pipeline executes the same commands a developer runs.

Jest compiles specs without the Angular template compiler, so it does not check the templates of
test host components. `npm run lint` therefore also runs `npm run lint:spec-templates`, which
compiles the specs ahead of time with `ngc`. It generates the OpenAPI types first, because the
types are not in Git.

## TypeScript settings

`tsconfig.json` turns on `strict` and `strictTemplates`, and both `tsconfig.app.json` and
`tsconfig.spec.json` inherit them without overriding. A type error in a component, a spec or a
template therefore fails the build wherever it is found.

`strictTemplates` also reports guards that guard against nothing — an optional chain or a
nullish coalesce whose left side can never be absent. Those are warnings rather than errors;
remove the guard rather than leaving it in, because a guard the compiler knows is dead tells
the next reader something untrue about the value.

`tsconfig.json` also makes the extended diagnostic `unusedStandaloneImports` (NG8113) an error.
A directive, component or pipe in the `imports` of a standalone component that its template does
not use fails the build, in application code and in test host components. Remove the import.

`tsconfig.json` also turns on these compiler checks:

| Setting                       | What fails the build                                                     |
| ----------------------------- | ------------------------------------------------------------------------ |
| `noImplicitOverride`          | A member that overrides a member of its base class without `override`    |
| `noImplicitReturns`           | A function that returns a value on one code path and nothing on another  |
| `noFallthroughCasesInSwitch`  | A `case` with code that falls through to the next `case`                 |
| `noUnusedLocals`              | An unused import, local variable or private member, such as an `inject()` |
| `noUnusedParameters`          | An unused parameter. Start its name with `_` when a signature needs it    |
| `strictInputAccessModifiers`  | A template that binds a `protected` or `private` input                   |

A component input that another template binds is therefore public: declare it as
`readonly name = input()`, without `protected`.

### Table cells

`strictTemplates` cannot check a `mat-table` cell on its own: `matCellDef` gives its row the type
`any`, so a cell that reads a field the row type no longer has still compiles. Pass the table's
data source to every cell and import `TypedMatCellDefDirective`, which infers the row type from it:

```html
<td mat-cell *matCellDef="let betrokkene; dataSource: betrokkenen()">
```

`eslint.config.js` rejects a `*matCellDef` without `dataSource:`.

## Testing Library rules

`eslint.config.js` prefers Testing Library queries over reaching into the DOM through Angular, and
`fromPartial` over casting an object literal through `unknown`. These rules are errors in every spec,
so a spec that breaks them fails `npm run lint`.

Use `getByRole` with an accessible name, and fall back to `getByLabelText` and `getByText` only
when no role fits. Where a third-party widget renders nothing queryable —
`ngx-editor` sets no role on its ProseMirror element, OpenLayers draws to a canvas, a file input
is `display: none` — disable the rule on that line with a comment saying which widget forces it.

Name the result of `render()` `view`, or destructure it: `const { fixture } = await render(...)`.

## Stylesheets

Stylelint checks the `.less` files in `src/main/app/src` and runs as part of `npm run lint`
(`npm run lint:styles` runs it on its own). Every `::ng-deep` is an error and fails the build.
Angular has deprecated `::ng-deep`: style through a CSS custom property, a global stylesheet or
the Angular Material theming API instead.

## Kotlin

`./gradlew detekt` runs `detektMain`, `detektTest`, `detektItest`, `detektLogFilter`, `detektDetektRules` and
`detektDetektRulesTest`. Each one analyses a source set with its compile classpath. Rules that need that type information, such as
`UnsafeCallOnNullableType` and `InjectDispatcher`, report nothing without it. `./gradlew build`
runs the same tasks, so CI checks the same rules. `detektApply` runs without type information and
only applies the fixes that detekt can make by itself.

The dependencies between the backend layers are not checked by detekt but by ArchUnit rules, which
run as a unit test. See [architectureRules.md](architectureRules.md).

## i18n message keys

`src/main/app/src/app/core/translations.spec.ts` reads `nl.json` and `en.json` and runs with
`npm test`. It checks two things:

- Every key is lowercase kebab-case in every segment. A segment contains only `a-z` and `0-9`,
  with a single `-` between words, and segments are separated by `.`. So the key is
  `afleidingswijze-brondatum.ingangsdatum-besluit`, not `afleidingswijzeBrondatum.INGANGSDATUM_BESLUIT`.
- `nl.json` and `en.json` hold the same keys.

The keys `" 1 "` to `" 14 "` and `" 7b "` are exempt. They only divide the JSON files into
sections, and no code looks them up.

When the check fails, rename the key in both files and change every place that uses it. Many keys
are built at runtime from a prefix and a backend enum value, a field name or a value from an
external register, such as `"taak.status." + taak.status`. The code converts these with `toI18nKey`
or the `i18nKey` pipe, which writes every segment in lowercase kebab-case
(`taak.status.NIET_TOEGEKEND` becomes `taak.status.niet-toegekend`). Rename such a key to what
`toI18nKey` makes of it. If you add a key that is built at runtime, convert it the same way,
otherwise the user sees the raw key.

## Conventions enforced by linters

Coding conventions that a linter can check are enforced there rather than only described in
`CLAUDE.md` and `.claude/rules/`:

| Convention                                                    | Enforced by                                                      |
| ------------------------------------------------------------- | ---------------------------------------------------------------- |
| No Jira ticket references (`PZ-…`, `DRT-…`) in code comments  | detekt `ForbiddenComment`, ESLint `no-warning-comments`          |
| Single-expression Kotlin functions use an expression body     | detekt `ExpressionBodySyntax`                                    |
| Kotlin files start with an SPDX header                        | detekt `AbsentOrWrongFileLicense`                                |
| Kotlin class names: `RestZaak`, not `RESTZaak`                | detekt `ClassNaming` (`classPattern`)                            |
| No `catch (exception: Exception)` in main code                | detekt `TooGenericExceptionCaught` (default)                     |
| No `requireNotNull` or `runCatching`                          | detekt `ForbiddenMethodCall`                                     |
| No `now()` without arguments of `LocalDate`, `ZonedDateTime` and the other `java.time` types; use `ZacTime`, or `ItestTime.kt` in the integration tests | detekt `ForbiddenMethodCall` |
| Boolean properties start with is/has/are/can/should           | detekt `BooleanPropertyNaming`                                   |
| A call with more than three arguments names them             | detekt `NamedArguments`, unless an argument is already named after its parameter |
| Kotlin imports are sorted in the IntelliJ IDEA order          | detekt `ImportOrdering` (ktlint wrapper), fixed by `detektApply` |
| No `LOG.debug` (free-text debug logging) in committed code      | detekt `ForbiddenMethodCall`                                     |
| The description of a `LogEvent` is fixed text                | detekt `LogEventDescriptionNotFixedText` (ZAC rule, `src/detektRules`) |
| A field of a `LogEvent` for a shared concept uses the name in `LogFieldNames` | detekt `NonStandardLogFieldName` (ZAC rule, `src/detektRules`) |
| No unused MockK stubs in unit tests                           | `UnnecessaryStubCheckingTestListener` in `ZacTestProjectConfig`  |
| No `NO_ERRORS_SCHEMA`, no `any`                               | ESLint `no-restricted-imports`, `@typescript-eslint/no-explicit-any` |
| Component inputs use `input()`, not the `@Input()` decorator  | ESLint `@angular-eslint/prefer-signals`                          |
| Component outputs use `output()`, not the `@Output()` decorator | ESLint `@angular-eslint/prefer-output-emitter-ref`            |
| No `ngOnChanges`, also in specs; react to inputs with `computed()`/`effect()` | ESLint `no-restricted-imports` (`OnChanges`, `SimpleChange(s)`), `no-restricted-properties` (calls), `@typescript-eslint/naming-convention` (members named `ngOnChanges`) |
| Strict equality only (`===`, `!==`), so a check for `null` cannot silently miss `undefined`, or the other way around | ESLint `eqeqeq` |
| No `Object.values()`: it loses the keys and their types; read the typed values, or keep the items in an array or a `Map`. Where only the values matter, disable the rule on that line and say why | ESLint `no-restricted-properties` |
| The frontend invalidates its cache only through `INVALIDATION_MAP` (ADR 0020) and `SCREEN_EVENT_MAP` (ADR 0023): no `invalidateQueries`, `refetchQueries`, `resetQueries`, `removeQueries`, `setQueriesData` or `refetch()`, no `refetchInterval`/`refetchOn*` options, no `staleTime` or `gcTime` of 0 and no spread of `LOAD_PER_VISIT` or `NOT_CACHED`, also in specs and without disable comments | ESLint `zac/cache-invalidation-only-in-maps` (`src/main/app/eslint-rules/`), off only in the files that apply the maps |
| A callback of `injectMutation` manages only the state of its component, and a write's effects live in its service (ADR 0027): no snackbar, navigation, download, `window.open`, `foutAfhandelen` or loading state in a callback of `injectMutation`, no callbacks given to `mutate` or `mutateAsync`, no `then`, `catch` or `finally` on `mutateAsync`, and no callback in the options of a write in a `*.service.ts` | ESLint `zac/mutation-callbacks-own-component-state` (`src/main/app/eslint-rules/`), off in specs, `src/test-helpers.ts` and `shared/dialog/dialog-write.ts` |
| Every segment of an i18n key is lowercase kebab-case          | `src/main/app/src/app/core/translations.spec.ts` (`npm test`)    |
| `nl.json` and `en.json` hold the same i18n keys               | `src/main/app/src/app/core/translations.spec.ts` (`npm test`)    |

### Fixing exception findings

`TooGenericExceptionCaught` reports a `catch` clause that is broader than the code in the `try`
block needs. `ForbiddenMethodCall` reports `runCatching`, which catches every exception, and
`requireNotNull`. Replacing `runCatching` with `catch (exception: Exception)` only swaps one finding
for the other. A generic catch swallows bugs: a `NullPointerException` from a
mistake in the `try` block gets handled like an expected failure. Catch the specific exception
types that the block can throw, and let everything else propagate:

```kotlin
try {
    drcClient.enkelvoudigInformatieobjectDelete(uuid)
} catch (drcRuntimeException: DrcRuntimeException) {
    LOG.warning { "Failed to delete document: ${drcRuntimeException.message}" }
} catch (processingException: ProcessingException) {
    LOG.warning { "Failed to delete document: ${processingException.message}" }
}
```

When the goal is cleanup on any failure rather than handling the failure, use `finally`. It
needs no catch at all:

```kotlin
var isWritten = false
try {
    return writeTo(path).also { isWritten = true }
} finally {
    if (!isWritten) Files.deleteIfExists(path)
}
```

`@Suppress("TooGenericExceptionCaught")` is a sign that the catch is too broad, not a way to
silence the finding. Keep it only for a deliberate boundary that must survive any failure,
such as a notification handler.

Instead of `requireNotNull`, make the value non-nullable where it is declared, or handle the
null case: `?: throw` a specific exception, or `checkNotNull` with a message when null can only
mean a programming error.

### Boolean property names

detekt `BooleanPropertyNaming` checks the name of every Kotlin boolean property and local variable against
`^(is|has|are|can|should)`. The rule's default pattern is `^(is|has|are)`; two prefixes are added because the
code has two kinds of boolean that none of the default prefixes describes:

- `can` for a permission: the `RestXxxRechten` models and the OPA policy outputs hold some forty permissions
  each named after a Dutch verb, such as `canLezen` and `canToevoegenInitiatorPersoon`. `isLezen` or
  `hasLezen` would say something else.
- `should` for an instruction in a request, such as `shouldIncludeGekoppeldeZaakDocumenten` on `RestInformatieobjectZoekParameters` and
  `shouldTakenVerlengen` on `RestZaakVerlengGegevens`: the client asks ZAC to do something, it does not
  describe a state.

The JSON name of a boolean on ZAC's own REST API follows the Kotlin property name, so renaming such a
property changes the API. JSON-B strips an `is` prefix, so an `is` property carries
`@get:JsonbProperty`, and `@set:JsonbProperty` when it is also read from a request. Where the JSON name
is a contract ZAC does not own, the annotation keeps the original name instead: the input of the OPA
policies, saved searches (`RestZoekParameters` and `FilterParameters` are stored as JSON in
`Zoekopdracht`) and external clients such as SmartDocuments. JPA entities keep their columns through
`@Column`.

## Using Visual Studio Code

Visual Studio Code does not report errors in HTML templates by default. The official
'Angular Language Service' extension adds them.
