/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
// Configured using https://github.com/angular-eslint/angular-eslint/blob/main/docs/CONFIGURING_FLAT_CONFIG.md
const eslint = require("@eslint/js");
const { defineConfig } = require("eslint/config");
const angular = require("angular-eslint");
const testingLibrary = require("eslint-plugin-testing-library");
const tseslint = require("typescript-eslint");
const cacheInvalidation = require("./eslint-rules/cache-invalidation-only-in-maps");
const mutationCallbacks = require("./eslint-rules/mutation-callbacks-own-component-state");

const zacPlugin = {
  meta: cacheInvalidation.plugin.meta,
  rules: {
    ...cacheInvalidation.plugin.rules,
    "mutation-callbacks-own-component-state": mutationCallbacks.rule,
  },
};

// Stylelint only sees .less files, so this catches ::ng-deep in inline component styles.
const noNgDeep = {
  selector:
    ":matches(Literal[value=/::ng-deep/], TemplateElement[value.raw=/::ng-deep/])",
  message:
    "Avoid ::ng-deep, Angular deprecated it. Style through a CSS custom property, a global stylesheet or the Angular Material theming API instead.",
};

// serializeDatesWithLocalOffset() makes the app send dates with the local offset, so a UTC string from Date never shows what is sent.
const noNativeDateIsoString = {
  selector:
    "CallExpression[callee.property.name='toISOString'][callee.object.type='NewExpression'][callee.object.callee.name='Date']",
  message:
    'Write the date as a literal with its offset, e.g. "2024-01-01T00:00:00.000+01:00", or use moment().toISOString(): the app sends dates with the local offset, new Date().toISOString() gives UTC.',
};

// The template rule requires `dataSource:` on every matCellDef, but only the component's imports make it typed:
// without TypedMatCellDefDirective the binding matches no directive, ngc stays silent and the row is any again.
const typedMatCellDefImport = {
  selector:
    "Program:has(ImportDeclaration[source.value='@angular/material/table'] ImportSpecifier[imported.name=/^(MatTableModule|MatCellDef)$/]):not(:has(ImportSpecifier[imported.name='TypedMatCellDefDirective']))",
  message:
    "Import TypedMatCellDefDirective next to MatTableModule or MatCellDef and add it to the component's imports. Without it the dataSource of *matCellDef binds to nothing and the row is typed any.",
};

// Date and time handling lives in src/app/date-time, see ADR-0015.
const DATE_TIME_MODULE = "src/app/date-time/**";
const dateTimeRestrictedImportPaths = [
  {
    name: "moment",
    message:
      "Handle dates in src/app/date-time and import from its index.ts, e.g. toApiDate() or fromApiDate().",
  },
  {
    name: "@angular/material-moment-adapter",
    message:
      "Use provideZacDateAdapter() or provideFilterDateFormats() from src/app/date-time.",
  },
];
const dateTimeRestrictedImportPatterns = [
  {
    group: ["**/date-time/*", "!**/date-time/index"],
    message: "Import src/app/date-time through its index.ts.",
  },
];
const dateTimeRestrictedSyntax = [
  {
    selector: "CallExpression[callee.property.name='toISOString']",
    message:
      "Send a date as toApiDate(value) from src/app/date-time: toISOString() turns a picked date into a UTC instant of another day.",
  },
  {
    selector:
      "CallExpression[callee.object.name='Date'][callee.property.name='parse']",
    message: "Read a date with fromApiDate(value) from src/app/date-time.",
  },
];

const restrictedImportPaths = [
  {
    name: "@angular/core",
    importNames: ["NO_ERRORS_SCHEMA"],
    message:
      "Import the real dependencies instead, so the compiler catches a missing declaration.",
  },
  {
    name: "@angular/core",
    importNames: ["OnChanges", "SimpleChange", "SimpleChanges"],
    message:
      "React to an input with computed() or effect() instead of ngOnChanges.",
  },
];
const restrictedSyntax = [noNgDeep, typedMatCellDefImport];
const removedTanStackHelperPatterns = [
  {
    group: [
      "**/shared/http/run-query",
      "**/shared/http/run-mutation",
      "**/shared/http/inject-mutation",
      "**/shared/http/merge-mutation-options",
      "./run-query",
      "./run-mutation",
      "./inject-mutation",
      "./merge-mutation-options",
    ],
    message:
      "Use injectQuery, injectMutation and queryClient.query from @tanstack/angular-query-experimental (ADR 0027).",
  },
];

const NO_DIRECT_HTTP_CLIENT_MESSAGE =
  "Call the ZAC API through ZacQueryClient, so every request is cached, retried and its failure is reported.";
const httpClientRestrictedImportPaths = [
  {
    name: "@angular/common/http",
    importNames: ["HttpClient"],
    message: NO_DIRECT_HTTP_CLIENT_MESSAGE,
  },
];
const httpClientRestrictedImportPatterns = [
  {
    group: ["**/http/http-client", "./http-client"],
    importNames: ["HttpClient"],
    message: NO_DIRECT_HTTP_CLIENT_MESSAGE,
  },
];
// ZacQueryClient and the typed HttpClient under it are the transport itself.
// The location service calls the external PDOK API and the translate loader reads static assets: neither is in the ZAC OpenAPI spec.
const DIRECT_HTTP_CLIENT_ALLOWED = [
  "src/app/shared/http/zac-query-client.ts",
  "src/app/shared/http/http-client.ts",
  "src/app/shared/location/location.service.ts",
  "src/app/core/translate-loader.service.ts",
  "src/app/app.config.ts",
  "**/*.spec.ts",
];

// Cache invalidation happens only in INVALIDATION_MAP (ADR 0020) and SCREEN_EVENT_MAP (ADR 0023). These files apply
// the maps; nothing else touches the cache that way.
// Specs are covered too: a spec drops a cached read, empties its query client or sets its defaults only through the
// test helpers forgetCachedRead(), clearQueryClient() and useQueryClientDefaults().
const CACHE_INVALIDATION_ALLOWED = [
  "src/app/shared/http/invalidation.ts",
  "src/app/shared/http/zac-query-client.ts",
  "src/app/core/websocket/screen-event-sync.ts",
  "src/test-helpers.ts",
  "setupJest.ts",
];

// Frozen lists: files that broke a rule when it was introduced. Never add a file; remove it once it complies, and
// delete the list (and its block below) when it is empty.
const EQEQEQ_FROZEN = [
  "src/app/admin/groep-signaleringen/groep-signaleringen.component.ts",
  "src/app/admin/mailtemplate-beheer.service.ts",
  "src/app/admin/mailtemplates/mailtemplates.component.ts",
  "src/app/admin/referentie-tabellen/referentie-tabel-item/referentie-tabel-value-dialog/referentie-tabel-value-dialog.component.ts",
  "src/app/admin/referentie-tabellen/referentie-tabellen.component.ts",
  "src/app/dashboard/dashboard-card/dashboard-card.component.ts",
  "src/app/dashboard/dashboard.component.ts",
  "src/app/dashboard/informatieobjecten-card/informatieobjecten-card.component.spec.ts",
  "src/app/dashboard/informatieobjecten-card/informatieobjecten-card.component.ts",
  "src/app/dashboard/taken-card/taken-card.component.spec.ts",
  "src/app/dashboard/taken-card/taken-card.component.ts",
  "src/app/dashboard/zaken-card/zaken-card.component.ts",
  "src/app/notities/notities.component.ts",
  "src/app/shared/form/radio/radio.spec.ts",
  "src/app/shared/location/location-util.ts",
  "src/app/shared/paginator/paginator-translator.ts",
  "src/app/shared/pipes/location.pipe.ts",
  "src/app/shared/table-zoek-filters/date-range-filter/date-range-filter.component.ts",
  "src/app/zaken/besluit-view/besluit-intrekken-dialog/besluit-intrekken-dialog.component.ts",
  "src/app/zoeken/model/zoek-parameters.ts",
  "src/app/zoeken/zoek/filters/zaak-betrokkene-filter/zaak-betrokkene-filter.component.ts",
];
const OBJECT_VALUES_FROZEN = [
  "src/app/admin/parameters-edit/steps/parameters-step-beeindiging/zaakbeeindiging-form.ts",
  "src/app/admin/parameters-edit/steps/parameters-step-koppelingen/koppelingen-form.ts",
  "src/app/admin/referentie-tabel.service.spec.ts",
  "src/app/core/service/util.service.ts",
  "src/app/core/websocket/websocket.service.ts",
  "src/app/fout-afhandeling/fout-afhandeling.service.ts",
  "src/app/formulieren/taken/model/goedkeuren-task-form.spec.ts",
  "src/app/formulieren/taken/model/goedkeuren-task-form.ts",
  "src/app/identity/identity.component.ts",
  "src/app/klanten/zoek/bedrijven/bedrijf-zoek.component.ts",
  "src/app/klanten/zoek/personen/persoon-zoek.component.ts",
  "src/app/mail/mail-create/mail-create.component.spec.ts",
  "src/app/mail/ontvangstbevestiging/ontvangstbevestiging.component.spec.ts",
  "src/app/shared/batch-progress/batch-process.service.ts",
  "src/app/shared/pipes/mimetypeToExtension.pipe.spec.ts",
  "src/app/zaken/intake-afronden-dialog/intake-afronden-dialog.component.spec.ts",
  "src/app/zoeken/model/zoek-parameters.ts",
  "src/app/zoeken/zoek/filters/multi-facet-filter/multi-facet-filter.component.ts",
];

const restrictedProperties = [
  {
    property: "ngOnChanges",
    message:
      "React to an input with computed() or effect() instead of ngOnChanges.",
  },
  ...["fetchQuery", "prefetchQuery"].map((property) => ({
    property,
    message:
      "Deprecated by TanStack: read once with queryClient.query(options), or show the data with injectQuery.",
  })),
  {
    property: "ensureQueryData",
    message:
      'Deprecated by TanStack: use queryClient.query({ ...options, staleTime: "static" }).',
  },
  {
    property: "getMutationCache",
    message:
      "Run a write with injectMutation and mutate or mutateAsync, so the mutation cache reports and invalidates it (ADR 0027).",
  },
];
const noObjectValues = {
  object: "Object",
  property: "values",
  message:
    "Read the typed controls or values instead, e.g. form.controls.name.getRawValue(), or keep the items in an array or a Map: Object.values() loses the keys and their types.",
};

const typeScriptLanguageOptions = {
  parserOptions: {
    project: "tsconfig.json",
    tsconfigRootDir: __dirname,
    sourceType: "module",
  },
};

module.exports = defineConfig(
  {
    ignores: ["dist/**", "coverage/**"],
  },
  {
    files: ["**/*.ts"],
    extends: [
      eslint.configs.recommended,
      tseslint.configs.recommended,
      angular.configs.tsRecommended,
    ],
    languageOptions: typeScriptLanguageOptions,
    linterOptions: { reportUnusedDisableDirectives: "error" },
    plugins: { zac: zacPlugin },
    rules: {
      [cacheInvalidation.RULE_NAME]: "error",
      [mutationCallbacks.RULE_NAME]: "error",
      /**
       * Any TypeScript source code (NOT TEMPLATE) related rules you wish to use/reconfigure over and above the
       * recommended set provided by the @angular-eslint project would go here.
       */
      "@angular-eslint/component-class-suffix": [
        "off",
        {
          suffixes: ["Component", "Page", "Dialog"],
        },
      ],
      "@angular-eslint/use-lifecycle-interface": "error",
      "@angular-eslint/prefer-standalone": "warn",
      "@angular-eslint/prefer-on-push-component-change-detection": "error",
      "@angular-eslint/prefer-inject": "error",
      "@angular-eslint/prefer-signals": [
        "error",
        {
          preferInputSignals: true,
          preferQuerySignals: false,
          preferReadonlySignalProperties: false,
        },
      ],
      "@angular-eslint/prefer-output-emitter-ref": "error",
      "@typescript-eslint/no-unused-vars": [
        "error",
        {
          args: "after-used",
          argsIgnorePattern: "^_",
          varsIgnorePattern: "^_",
          caughtErrorsIgnorePattern: "^_",
        },
      ],
      "no-restricted-imports": [
        "error",
        {
          paths: [
            ...restrictedImportPaths,
            ...dateTimeRestrictedImportPaths,
            ...httpClientRestrictedImportPaths,
          ],
          patterns: [
            ...dateTimeRestrictedImportPatterns,
            ...httpClientRestrictedImportPatterns,
            ...removedTanStackHelperPatterns,
          ],
        },
      ],
      "no-restricted-properties": [
        "error",
        ...restrictedProperties,
        noObjectValues,
      ],
      // Strict equality only, so a check for null cannot silently miss undefined, or the other way around.
      eqeqeq: "error",
      // Rejects a member named ngOnChanges, also in specs: the spec block replaces no-restricted-syntax with
      // warnings, while no block touches this rule. Together with the OnChanges import ban above.
      "@typescript-eslint/naming-convention": [
        "error",
        {
          selector: "memberLike",
          filter: { regex: "^ngOnChanges$", match: true },
          format: null,
          custom: { regex: "^ngOnChanges$", match: false },
        },
      ],
      "no-restricted-syntax": [
        "error",
        ...restrictedSyntax,
        ...dateTimeRestrictedSyntax,
      ],
      // Jira ticket references belong in commit messages and pull request descriptions, not in code.
      // ESLint has no rule with a custom message for comment contents, so this one reports the matched term.
      "no-warning-comments": [
        "error",
        { terms: ["pz-", "drt-"], location: "anywhere" },
      ],
    },
  },
  {
    // dialog-write.ts hands the outcome of the caller's mutation to the dialog that runs it; a spec awaits the
    // outcome of a write to assert on it.
    files: [
      "src/app/shared/dialog/dialog-write.ts",
      "src/**/*.spec.ts",
      "src/test-helpers.ts",
    ],
    rules: { [mutationCallbacks.RULE_NAME]: "off" },
  },
  {
    files: CACHE_INVALIDATION_ALLOWED,
    rules: { [cacheInvalidation.RULE_NAME]: "off" },
  },
  {
    files: DIRECT_HTTP_CLIENT_ALLOWED,
    rules: {
      "no-restricted-imports": [
        "error",
        {
          paths: [...restrictedImportPaths, ...dateTimeRestrictedImportPaths],
          patterns: [
            ...dateTimeRestrictedImportPatterns,
            ...removedTanStackHelperPatterns,
          ],
        },
      ],
    },
  },
  {
    files: [DATE_TIME_MODULE],
    rules: {
      "no-restricted-imports": [
        "error",
        {
          paths: [...restrictedImportPaths, ...httpClientRestrictedImportPaths],
          patterns: [
            ...httpClientRestrictedImportPatterns,
            ...removedTanStackHelperPatterns,
          ],
        },
      ],
      "no-restricted-syntax": [
        "error",
        ...restrictedSyntax,
        noNativeDateIsoString,
      ],
    },
  },
  {
    files: ["**/*.spec.ts"],
    extends: [testingLibrary.configs["flat/angular"]],
    languageOptions: typeScriptLanguageOptions,
    rules: {
      "testing-library/no-debugging-utils": "error",
      "testing-library/no-test-id-queries": "error",
      "testing-library/prefer-explicit-assert": [
        "error",
        { assertion: "toBeInTheDocument" },
      ],
      "testing-library/prefer-user-event": "warn",
      "testing-library/prefer-user-event-setup": "warn",
      "testing-library/no-node-access": "warn",
      "testing-library/no-render-in-lifecycle": "warn",
      "testing-library/render-result-naming-convention": "off",
      // testing-library/no-node-access only sees specs that import @testing-library/*,
      // so it cannot reach the specs that query the DOM through Angular's TestBed
      // instead. These two selectors cover that gap.
      "no-restricted-syntax": [
        "warn",
        noNgDeep,
        noNativeDateIsoString,
        {
          selector:
            "CallExpression[callee.object.name='By'][callee.property.name='css']",
          message:
            "Use Testing Library instead of By.css: query by role or label, e.g. screen.getByRole('button', { name: '…' }). See https://testing-library.com/docs/queries/about/#priority",
        },
        {
          selector: "MemberExpression[property.name=/^querySelector(All)?$/]",
          message:
            "Use Testing Library instead of querySelector: query by role or label, e.g. screen.getByRole('row', { name: '…' }) with within(). See https://testing-library.com/docs/queries/about/#priority",
        },
        {
          selector:
            "TSAsExpression > TSAsExpression[typeAnnotation.type='TSUnknownKeyword'] > ObjectExpression.expression",
          message:
            "Use fromPartial<T>({ … }) from src/test-helpers instead of casting an object literal through unknown: it keeps the fields you do write type-checked.",
        },
      ],
    },
  },
  {
    files: EQEQEQ_FROZEN,
    rules: {
      eqeqeq: "off",
    },
  },
  {
    files: OBJECT_VALUES_FROZEN,
    rules: {
      "no-restricted-properties": ["error", ...restrictedProperties],
    },
  },
  {
    files: ["**/*.html"],
    extends: [
      angular.configs.templateRecommended,
      angular.configs.templateAccessibility,
    ],
    rules: {
      "@angular-eslint/template/prefer-control-flow": "error",
      "@angular-eslint/template/prefer-at-else": "error",
      "@angular-eslint/template/eqeqeq": "error",
      "@angular-eslint/template/no-autofocus": "error",
      "@angular-eslint/template/label-has-associated-control": "error",
      "@angular-eslint/template/click-events-have-key-events": "error",
      "@angular-eslint/template/interactive-supports-focus": "error",
      "@angular-eslint/template/elements-content": "error",
      "no-restricted-syntax": [
        "error",
        {
          selector:
            "Template:has(> TextAttribute[name='matCellDef']):not(:has(> BoundAttribute[name='matCellDefDataSource']))",
          message:
            'Pass the table data source to the cell, e.g. *matCellDef="let row; dataSource: rows()", and import TypedMatCellDefDirective. Without it the row is typed any and the compiler cannot check the fields the cell reads.',
        },
      ],
    },
  },
);
