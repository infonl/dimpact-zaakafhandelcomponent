/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const assert = require("node:assert/strict");
const { readdirSync, readFileSync } = require("node:fs");
const path = require("node:path");
const { describe, it } = require("node:test");
const { Linter, RuleTester } = require("eslint");
const tseslint = require("typescript-eslint");
const { RULE_NAME, plugin } = require("./cache-invalidation-only-in-maps");

RuleTester.describe = describe;
RuleTester.it = it;

const ruleTester = new RuleTester({
  languageOptions: { parser: tseslint.parser },
});

const rule = plugin.rules["cache-invalidation-only-in-maps"];

const invalid = (kind, code, messageId) => ({
  name: `${kind}: ${code}`,
  code,
  errors: [{ messageId }],
});

ruleTester.run(RULE_NAME, rule, {
  valid: [
    "queryClient.setQueryData(['x'], 1);",
    "queryClient.getQueryCache().subscribe(() => undefined);",
    "queryClient.cancelQueries({ queryKey: ['x'] });",
    "this.form.reset(); this.selection.clear();",
    "const queries = [a, b]; const first = queries[index];",
    "injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime: 1 }));",
    "injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime: (query) => (query.state.dataUpdatedAt < since ? StaleTimes.Instant : 1) }));",
    "let staleTime = 0; staleTime = 5; injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime }));",
  ],
  invalid: [
    invalid(
      "a method name computed from constants",
      "queryClient['invalidate' + 'Queries']({ queryKey: ['x'] });",
      "method",
    ),
    invalid(
      "a method name computed from constants",
      "const method = 'invalidateQueries'; queryClient[method]({ queryKey: ['x'] });",
      "method",
    ),
    invalid(
      "a method name computed from constants",
      "const part = 'Queries'; queryClient[`refetch${part}`]();",
      "method",
    ),
    invalid(
      "a method name computed from constants",
      "Reflect.get(queryClient, 'invalidate' + 'Queries').call(queryClient);",
      "method",
    ),
    invalid(
      "a method name computed from constants",
      "(window as any)['__TANSTACK_QUERY_CLIENT__']['invalidate' + 'Queries']();",
      "method",
    ),

    invalid(
      "a method name that no constant gives",
      "queryClient[methodName]({ queryKey: ['x'] });",
      "computed",
    ),
    invalid(
      "a method name that no constant gives",
      "this.queryClient[methodName].call(this.queryClient);",
      "computed",
    ),
    invalid(
      "a method name that no constant gives",
      "Reflect.get(queryClient, methodName)();",
      "computed",
    ),

    invalid(
      "a method of the query cache or of a query in it",
      "queryClient.getQueryCache().find({ queryKey: ['x'] })?.invalidate();",
      "queryMethod",
    ),
    invalid(
      "a method of the query cache or of a query in it",
      "queryClient.getQueryCache().find({ queryKey: ['x'] })?.fetch();",
      "queryMethod",
    ),
    invalid(
      "a method of the query cache or of a query in it",
      "queryClient.getQueryCache().findAll().forEach((query) => query.reset());",
      "queryMethod",
    ),
    invalid(
      "a method of the query cache or of a query in it",
      "const query = queryClient.getQueryCache().find({ queryKey: ['x'] }); query?.setData(1);",
      "queryMethod",
    ),
    invalid(
      "a method of the query cache or of a query in it",
      "queryClient.getQueryCache().clear();",
      "queryMethod",
    ),
    invalid(
      "a method of the query cache or of a query in it",
      "queryClient.clear();",
      "queryMethod",
    ),

    invalid(
      "a method that changes the defaults of every query",
      "queryClient.setQueryDefaults(['x'], { gcTime: 5 });",
      "method",
    ),
    invalid(
      "a method that changes the defaults of every query",
      "queryClient.setDefaultOptions({ queries: { gcTime: 5 } });",
      "method",
    ),

    invalid(
      "a stale time of 0 or less, also through a constant, a type assertion or a function",
      "injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime: -1 }));",
      "notCached",
    ),
    invalid(
      "a stale time of 0 or less, also through a constant, a type assertion or a function",
      "injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime: 0 as const }));",
      "notCached",
    ),
    invalid(
      "a stale time of 0 or less, also through a constant, a type assertion or a function",
      "const ZERO = 0; injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime: ZERO }));",
      "notCached",
    ),
    invalid(
      "a stale time of 0 or less, also through a constant, a type assertion or a function",
      "const staleTime = 0; injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime }));",
      "notCached",
    ),
    invalid(
      "a stale time of 0 or less, also through a constant, a type assertion or a function",
      "injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime: () => 0 }));",
      "notCached",
    ),
    invalid(
      "a stale time of 0 or less, also through a constant, a type assertion or a function",
      "injectQuery(() => ({ queryKey: ['x'], queryFn, staleTime: StaleTimes['Inst' + 'ant'] }));",
      "notCached",
    ),

    invalid(
      "an option name computed from constants",
      "injectQuery(() => ({ queryKey: ['x'], queryFn, ['refetchOn' + 'Mount']: 'always' }));",
      "option",
    ),

    {
      name: "an alias of an option object that skips the cache",
      code: "const PER_VISIT = LOAD_PER_VISIT; injectQuery(() => ({ queryKey: ['x'], queryFn, ...PER_VISIT }));",
      errors: [{ messageId: "notCachedSpread", data: { name: "PER_VISIT" } }],
    },
  ],
});

describe(`a configuration comment for ${RULE_NAME}`, () => {
  it("is reported when it lowers the rule to a warning", () => {
    const messages = new Linter().verify(
      `/* eslint ${RULE_NAME}: "warn" */\nqueryClient.setQueryData(['x'], 1);`,
      {
        plugins: { zac: plugin },
        rules: { [RULE_NAME]: "error" },
      },
    );

    assert.deepEqual(
      messages.map(({ messageId }) => messageId),
      ["disable"],
    );
  });
});

function sourceFiles(directory) {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const file = path.join(directory, entry.name);
    if (entry.isDirectory())
      return entry.name === "generated" ? [] : sourceFiles(file);
    return entry.name.endsWith(".ts") ? [file] : [];
  });
}

describe(`the source of the app`, () => {
  it(`turns ${RULE_NAME} off in no configuration comment, which would stop the rule before it can report it`, () => {
    const configurationComment = new RegExp(
      String.raw`/\*\s*eslint\s[^*]*${RULE_NAME}`,
    );

    const filesThatTurnTheRuleOff = sourceFiles(
      path.join(__dirname, "..", "src"),
    ).filter((file) => configurationComment.test(readFileSync(file, "utf-8")));

    assert.deepEqual(filesThatTurnTheRuleOff, []);
  });
});
