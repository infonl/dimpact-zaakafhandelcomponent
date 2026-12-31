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
const materialAttributes = require("./eslint-rules/material-attributes-are-imported");
const mutationCallbacks = require("./eslint-rules/mutation-callbacks-own-component-state");
const privateMembers = require("./eslint-rules/no-private-member-access");

const zacPlugin = {
  meta: cacheInvalidation.plugin.meta,
  rules: {
    ...cacheInvalidation.plugin.rules,
    "material-attributes-are-imported": materialAttributes.rule,
    "mutation-callbacks-own-component-state": mutationCallbacks.rule,
    "no-private-member-access": privateMembers.rule,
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

const withAttribute = (names) =>
  `:has(> :matches(TextAttribute, BoundAttribute)[name=/^(${names})$/])`;
const withoutName = `:not(${withAttribute("aria-label|ariaLabel|aria-labelledby|title")})`;
const notHidden = `:not(${withAttribute("aria-hidden")})`;

// The accessibility rules of angular-eslint accept a button that contains an icon and skip Angular components.
const accessibleTemplates = [
  {
    selector: `Element[name=/^(a|button)$/]${withAttribute("mat-icon-button|matIconButton|mat-fab|matFab|mat-mini-fab|matMiniFab")}${withoutName}${notHidden}`,
    message:
      "Give a button with only an icon a name, e.g. [attr.aria-label]=\"'actie.sluiten' | translate\": a screen reader does not read the icon, and a matTooltip is only a description.",
  },
  {
    selector: "Element[name='mat-icon']:has(> BoundEvent[name='click'])",
    message:
      'Put the icon in a <button type="button" mat-icon-button> with a name and handle the click there: an icon cannot get the keyboard focus and is hidden from a screen reader.',
  },
  {
    selector: `Element[name='mat-card-title']:not(${withAttribute("role")}):not(:has(Element[name=/^h[1-6]$/]))`,
    message:
      'Make the card title a heading with role="heading" and aria-level: mat-card-title is a plain element for a screen reader.',
  },
  {
    selector:
      "Element[name='mat-toolbar']:has(> TextAttribute[name='role'][value='heading'])",
    message:
      "Put the heading role and aria-level on the title inside the toolbar: on the toolbar itself, the heading includes the text of its buttons.",
  },
  {
    // A mat-icon is already hidden from a screen reader, with everything in it.
    selector: `Element[name=/^mat-(progress-bar|progress-spinner|spinner)$/]${withoutName}${notHidden}:not(Element[name='mat-icon'] *)`,
    message:
      'Give the progress indicator a name, e.g. [attr.aria-label]="\'msg.loading\' | translate", or aria-hidden="true" when the text next to it already says what happens.',
  },
];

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
const restrictedImportPatterns = [
  {
    group: [
      "@angular/cdk/testing",
      "@angular/cdk/testing/**",
      "@angular/material/*/testing",
    ],
    message:
      "Use Testing Library instead of a component harness: query with screen.getByRole() and act with userEvent. See https://testing-library.com/docs/queries/about/#priority",
  },
];
const restrictedSyntax = [noNgDeep, typedMatCellDefImport];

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

const unsafeAnyRules = Object.fromEntries(
  [
    "no-unsafe-argument",
    "no-unsafe-assignment",
    "no-unsafe-call",
    "no-unsafe-member-access",
    "no-unsafe-return",
  ].map((rule) => [`@typescript-eslint/${rule}`, "off"]),
);

module.exports = defineConfig(
  {
    ignores: ["dist/**", "coverage/**", "src/generated/**"],
  },
  {
    files: ["**/*.ts"],
    extends: [
      eslint.configs.recommended,
      tseslint.configs.strictTypeChecked,
      tseslint.configs.stylisticTypeChecked,
      angular.configs.tsRecommended,
    ],
    languageOptions: typeScriptLanguageOptions,
    linterOptions: { reportUnusedDisableDirectives: "error" },
    plugins: { zac: zacPlugin },
    rules: {
      [cacheInvalidation.RULE_NAME]: "error",
      [materialAttributes.RULE_NAME]: "error",
      [mutationCallbacks.RULE_NAME]: "error",
      [privateMembers.RULE_NAME]: "error",
      "@angular-eslint/component-max-inline-declarations": "error",
      "@angular-eslint/component-selector": [
        "error",
        { type: "element", prefix: "zac", style: "kebab-case" },
      ],
      "@angular-eslint/computed-must-return": "error",
      "@angular-eslint/consistent-component-styles": "error",
      "@angular-eslint/contextual-decorator": "error",
      "@angular-eslint/directive-selector": [
        "error",
        { type: "attribute", prefix: "zac", style: "camelCase" },
      ],
      "@angular-eslint/inject-at-top": "error",
      "@angular-eslint/no-async-lifecycle-method": "error",
      "@angular-eslint/no-attribute-decorator": "error",
      "@angular-eslint/no-developer-preview": "error",
      "@angular-eslint/no-duplicates-in-metadata-arrays": "error",
      "@angular-eslint/no-experimental": "error",
      "@angular-eslint/no-forward-ref": "error",
      "@angular-eslint/no-global-document": "error",
      "@angular-eslint/no-implicit-take-until-destroyed": "error",
      "@angular-eslint/no-input-prefix": "error",
      "@angular-eslint/no-lifecycle-call": "error",
      "@angular-eslint/no-pipe-impure": "error",
      "@angular-eslint/no-queries-metadata-property": "error",
      "@angular-eslint/no-uncalled-signals": "error",
      "@angular-eslint/pipe-prefix": ["error", { prefixes: ["zac"] }],
      "@angular-eslint/prefer-host-metadata-property": "error",
      "@angular-eslint/prefer-output-readonly": "error",
      "@angular-eslint/prefer-service-decorator": "error",
      "@angular-eslint/prefer-signal-model": "error",
      "@angular-eslint/reactive-context-must-read-signal": "error",
      "@angular-eslint/relative-url-prefix": "error",
      "@angular-eslint/require-lifecycle-on-prototype": "error",
      "@angular-eslint/sort-keys-in-type-decorator": "error",
      "@angular-eslint/sort-lifecycle-methods": "error",
      "@angular-eslint/use-component-view-encapsulation": "error",
      "@angular-eslint/use-lifecycle-interface": "error",
      "@angular-eslint/prefer-signals": [
        "error",
        {
          preferInputSignals: true,
          preferQuerySignals: false,
          preferReadonlySignalProperties: true,
        },
      ],
      "@angular-eslint/prefer-output-emitter-ref": "error",
      // void is a valid type argument for a TanStack mutation, MatDialog and jest.fn, but this rule rejects it.
      "@typescript-eslint/no-invalid-void-type": "off",
      // String(value) on an unknown value is on purpose; the restrict-* rules cover templates and +.
      "@typescript-eslint/no-base-to-string": "off",
      // View models and the stubs in specs are object literals with the shape of the class.
      "@typescript-eslint/no-unsafe-class-instance-assignment": "off",
      // StaleTimes is easier to read as minutes times seconds.
      "@typescript-eslint/prefer-literal-enum-member": "off",
      // Its fix is a non-null assertion, which no-non-null-assertion rejects.
      "@typescript-eslint/non-nullable-type-assertion-style": "off",
      "@typescript-eslint/consistent-type-definitions": ["error", "type"],
      "@typescript-eslint/dot-notation": [
        "error",
        {
          allowPrivateClassPropertyAccess: true,
          allowProtectedClassPropertyAccess: true,
        },
      ],
      "@typescript-eslint/no-confusing-void-expression": [
        "error",
        { ignoreArrowShorthand: true },
      ],
      "@typescript-eslint/no-empty-function": [
        "error",
        { allow: ["arrowFunctions", "methods"] },
      ],
      // `||` on text, numbers and booleans is deliberate here: an empty text counts as missing.
      "@typescript-eslint/prefer-nullish-coalescing": [
        "error",
        { ignorePrimitives: { boolean: true, number: true, string: true } },
      ],
      // Filters and search terms are JSON records: a cleared one has to lose its key.
      "@typescript-eslint/no-dynamic-delete": "off",
      "@typescript-eslint/no-extraneous-class": [
        "error",
        { allowStaticOnly: true, allowWithDecorator: true },
      ],
      "@typescript-eslint/restrict-template-expressions": [
        "error",
        {
          allowAny: false,
          allowBoolean: false,
          allowNever: false,
          allowNullish: false,
          allowNumber: true,
          allowRegExp: false,
        },
      ],
      // Angular's Validators are static methods that do not use this.
      "@typescript-eslint/unbound-method": ["error", { ignoreStatic: true }],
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
            ...restrictedImportPatterns,
            ...dateTimeRestrictedImportPatterns,
            ...httpClientRestrictedImportPatterns,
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
      // Rejects a member named ngOnChanges, also in specs: the spec block replaces no-restricted-syntax,
      // while no block touches this rule. Together with the OnChanges import ban above.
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
    // The matchers and mocks of Jest are typed as `any`, so these rules find the test tools and not mistakes.
    files: ["src/**/*.spec.ts", "src/test-helpers.ts"],
    rules: unsafeAnyRules,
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
            ...restrictedImportPatterns,
            ...dateTimeRestrictedImportPatterns,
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
            ...restrictedImportPatterns,
            ...httpClientRestrictedImportPatterns,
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
      // expect(service.method) only reads the mock, it never calls the method without its object.
      "@typescript-eslint/unbound-method": "off",
      // Specs reject with HttpErrorResponse, as the app does. It implements Error but does not extend it.
      "@typescript-eslint/prefer-promise-reject-errors": "off",
      // Test host components keep their template next to the test that uses it.
      "@angular-eslint/component-max-inline-declarations": "off",
      "testing-library/no-debugging-utils": "error",
      "testing-library/no-test-id-queries": "error",
      "testing-library/prefer-explicit-assert": [
        "error",
        { assertion: "toBeInTheDocument" },
      ],
      "testing-library/prefer-user-event": "error",
      "testing-library/prefer-user-event-setup": "error",
      "no-restricted-syntax": [
        "error",
        noNgDeep,
        noNativeDateIsoString,
        {
          selector:
            "CallExpression[callee.object.name='By'][callee.property.name=/^(css|directive)$/]",
          message:
            "Use Testing Library instead of By.css and By.directive: query by role or label, e.g. screen.getByRole('button', { name: '…' }). See https://testing-library.com/docs/queries/about/#priority",
        },
        {
          selector:
            "CallExpression[callee.object.name='TestBed'][callee.property.name='createComponent']",
          message:
            "Use render() from @testing-library/angular instead of TestBed.createComponent: it runs change detection after user events, findBy* and waitFor.",
        },
        {
          selector:
            "CallExpression:matches([callee.name=/^(detectChanges|autoDetectChanges)$/], [callee.property.name=/^(detectChanges|autoDetectChanges)$/])",
          message:
            "render() runs change detection after user events and during findBy* and waitFor. After a request, a control or a signal changed, await screen.findBy…() or waitFor().",
        },
        {
          selector:
            "CallExpression[callee.property.name='setInput']:matches([callee.object.name='componentRef'], [callee.object.property.name='componentRef'])",
          message:
            "Change an input with await rerender({ inputs: { … }, partialUpdate: true }) from render().",
        },
        {
          selector:
            "Program:not(:has(ImportDeclaration[source.value=/^@testing-library/])) MemberExpression[property.name=/^querySelector(All)?$/]",
          message:
            "Use Testing Library instead of querySelector: query by role or label, e.g. screen.getByRole('row', { name: '…' }) with within(). See https://testing-library.com/docs/queries/about/#priority",
        },
        {
          selector:
            "Program:has(ImportSpecifier[imported.name='render']) MemberExpression[object.name='TestBed'][property.name!='inject']",
          message:
            "A spec that renders uses TestBed only for TestBed.inject(). Pass providers and imports to render(), and set up service spies in its configureTestBed option.",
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
    files: ["**/*.html"],
    extends: [
      angular.configs.templateRecommended,
      angular.configs.templateAccessibility,
    ],
    rules: {
      "@angular-eslint/template/attributes-order": "error",
      "@angular-eslint/template/button-has-type": "error",
      "@angular-eslint/template/conditional-complexity": "error",
      "@angular-eslint/template/cyclomatic-complexity": [
        "error",
        { maxComplexity: 15 },
      ],
      "@angular-eslint/template/no-any": "error",
      "@angular-eslint/template/no-duplicate-attributes": [
        "error",
        { allowStylePrecedenceDuplicates: true },
      ],
      "@angular-eslint/template/no-empty-control-flow": "error",
      "@angular-eslint/template/no-inline-styles": [
        "error",
        { allowBindToStyle: true },
      ],
      "@angular-eslint/template/no-interpolation-in-attributes": "error",
      "@angular-eslint/template/no-multi-token-class-key": "error",
      "@angular-eslint/template/no-nested-tags": "error",
      "@angular-eslint/template/no-non-null-assertion": "error",
      "@angular-eslint/template/no-outerhtml": "error",
      "@angular-eslint/template/no-positive-tabindex": "error",
      "@angular-eslint/template/prefer-at-else": "error",
      "@angular-eslint/template/prefer-at-empty": "error",
      "@angular-eslint/template/prefer-built-in-pipes": "error",
      "@angular-eslint/template/prefer-class-binding": "error",
      "@angular-eslint/template/prefer-contextual-for-variables": "error",
      "@angular-eslint/template/prefer-let-for-async-pipe": "error",
      "@angular-eslint/template/prefer-self-closing-tags": "error",
      "@angular-eslint/template/prefer-static-string-properties": "error",
      "@angular-eslint/template/prefer-style-binding": "error",
      "@angular-eslint/template/prefer-template-literal": "error",
      "@angular-eslint/template/require-switch-default": "error",
      "@angular-eslint/template/use-track-by-function": "error",
      "no-restricted-syntax": [
        "error",
        {
          selector:
            "Template:has(> TextAttribute[name='matCellDef']):not(:has(> BoundAttribute[name='matCellDefDataSource']))",
          message:
            'Pass the table data source to the cell, e.g. *matCellDef="let row; dataSource: rows()", and import TypedMatCellDefDirective. Without it the row is typed any and the compiler cannot check the fields the cell reads.',
        },
        ...accessibleTemplates,
      ],
    },
  },
  {
    // TODO PZ-13867: these specs still read private members. Remove a spec from this list when it no longer does.
    files: [
      "src/app/documenten/ontkoppelde-documenten-list/ontkoppelde-documenten-list.component.spec.ts",
      "src/app/formulieren/formio-wrapper/formio-wrapper.component.spec.ts",
      "src/app/informatie-objecten/informatie-object-add/informatie-object-add.component.spec.ts",
      "src/app/informatie-objecten/informatie-object-edit/informatie-object-edit.component.spec.ts",
      "src/app/productaanvragen/inbox-productaanvragen-list/inbox-productaanvragen-list.component.spec.ts",
      "src/app/taken/taak-view/formio/formio-setup-service.brondatum-field.spec.ts",
      "src/app/taken/taak-view/formio/formio-setup-service.documents-field.spec.ts",
      "src/app/taken/taak-view/formio/formio-setup-service.row-link-column.spec.ts",
      "src/app/taken/taak-view/formio/formio-setup-service.signing-datagrids.spec.ts",
      "src/app/taken/taak-view/formio/formio-setup-service.smart-documents.spec.ts",
      "src/app/taken/taak-view/formio/formio-setup-service.spec.ts",
      "src/app/taken/taak-view/formio/formio-setup-service.vertrouwelijkheidaanduiding-field.spec.ts",
      "src/app/taken/taak-view/taak-view.component.spec.ts",
      "src/app/taken/taken-verdelen-dialog/taken-verdelen-dialog.component.spec.ts",
      "src/app/taken/taken-werkvoorraad/taken-werkvoorraad.component.spec.ts",
      "src/app/zaken/zaak-afbreken-dialog-form/zaak-afbreken-dialog-form.component.spec.ts",
      "src/app/zaken/zaak-create/zaak-create.component.spec.ts",
      "src/app/zaken/zaak-details-wijzigen/zaak-details-wijzigen.component.spec.ts",
      "src/app/zaken/zaak-view/zaak-view.component.betrokkenen.spec.ts",
      "src/app/zaken/zaak-view/zaak-view.component.side-actions.spec.ts",
      "src/app/zaken/zaak-view/zaak-view.component.spec.ts",
      "src/app/zaken/zaken-afgehandeld/zaken-afgehandeld.component.spec.ts",
      "src/app/zaken/zaken-werkvoorraad/zaken-werkvoorraad.component.spec.ts",
      "src/app/zoeken/zoek/zoek.component.spec.ts",
    ],
    rules: { [privateMembers.RULE_NAME]: "off" },
  },
);
