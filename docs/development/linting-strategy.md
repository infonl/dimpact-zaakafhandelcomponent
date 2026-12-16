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

## Warnings of strictTemplates

`strictTemplates` reports guards that guard against nothing — an optional chain or a
nullish coalesce whose left side can never be absent. Those are warnings rather than errors;
remove the guard rather than leaving it in, because a guard the compiler knows is dead tells
the next reader something untrue about the value.

## Kotlin

`./gradlew detekt` runs `detektMain`, `detektTest`, `detektItest`, `detektLogFilter`, `detektDetektRules` and
`detektDetektRulesTest`. Each one analyses a source set with its compile classpath. Rules that need that type information, such as
`UnsafeCallOnNullableType` and `InjectDispatcher`, report nothing without it. `./gradlew build`
runs the same tasks, so CI checks the same rules. `detektApply` runs without type information and
only applies the fixes that detekt can make by itself.

The dependencies between the backend layers are not checked by detekt but by ArchUnit rules, which
run as a unit test. See [architectureRules.md](architectureRules.md).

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

## i18n message keys

When `src/main/app/src/app/core/translations.spec.ts` fails on a key, rename the key in both
`nl.json` and `en.json` and change every place that uses it. Many keys are built at runtime from
a prefix and a backend enum value, a field name or a value from an external register, such as
`"taak.status." + taak.status`. The code converts these with `toI18nKey`
or the `i18nKey` pipe, which writes every segment in lowercase kebab-case
(`taak.status.NIET_TOEGEKEND` becomes `taak.status.niet-toegekend`). Rename such a key to what
`toI18nKey` makes of it. If you add a key that is built at runtime, convert it the same way,
otherwise the user sees the raw key.

## Using Visual Studio Code

Visual Studio Code does not report errors in HTML templates by default. The official
'Angular Language Service' extension adds them.
