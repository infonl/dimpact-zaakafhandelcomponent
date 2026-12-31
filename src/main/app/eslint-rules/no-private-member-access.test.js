/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const { describe, it } = require("node:test");
const path = require("node:path");
const { RuleTester } = require("eslint");
const tseslint = require("typescript-eslint");
const { RULE_NAME, rule } = require("./no-private-member-access");

RuleTester.describe = describe;
RuleTester.it = it;

const ruleTester = new RuleTester({
  languageOptions: {
    parser: tseslint.parser,
    parserOptions: {
      projectService: {
        allowDefaultProject: ["*.ts"],
        defaultProject: "tsconfig.json",
      },
      tsconfigRootDir: path.join(__dirname, ".."),
    },
  },
});

const classes = `
export {};
class Base { protected shared = 1; }
class Screen extends Base {
  readonly title = "";
  protected form = { value: 1 };
  private save() {}
  private static count = 0;
}
declare const screen: Screen;
declare const maybeScreen: Screen | undefined;
declare const jest: { spyOn(object: unknown, name: unknown): void };
`;

const valid = (code) => ({ code: classes + code, filename: "file.ts" });
const invalid = (code, messageId = "privateMember") => ({
  ...valid(code),
  errors: [{ messageId }],
});

ruleTester.run(RULE_NAME, rule, {
  valid: [
    valid('screen["title"];'),
    valid('type Title = Screen["title"];'),
    valid('declare const row: Record<string, number>; row["form"];'),
    valid('class Own { private name = ""; read() { return this["name"]; } }'),
    valid('class Child extends Base { read() { return this["shared"]; } }'),
    valid("screen as unknown as { title: string };"),
    valid("({ form: 1 }) as unknown as Screen;"),
    valid("screen as unknown as Screen;"),
    valid('jest.spyOn(screen, "title" as never);'),
  ],
  invalid: [
    invalid('screen["form"];'),
    invalid('screen["save"]();'),
    invalid('screen["shared"];'),
    invalid('Screen["count"];'),
    invalid('maybeScreen?.["form"];'),
    invalid('const name = "form"; screen[name];'),
    invalid('type Form = Screen["form"];'),
    invalid('class Host { read() { return screen["form"]; } }'),
    invalid("screen as unknown as { save: () => void };", "privateMemberCast"),
    invalid("screen as never as { save: () => void };", "privateMemberCast"),
    invalid(
      "Screen.prototype as unknown as Record<string, () => void>;",
      "privateMemberCast",
    ),
    invalid('jest.spyOn(screen, "save" as never);'),
  ],
});
