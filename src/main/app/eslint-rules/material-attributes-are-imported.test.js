/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { after, describe, it } = require("node:test");
const { RuleTester } = require("eslint");
const tseslint = require("typescript-eslint");
const { RULE_NAME, rule } = require("./material-attributes-are-imported");

RuleTester.describe = describe;
RuleTester.it = it;

const ruleTester = new RuleTester({
  languageOptions: { parser: tseslint.parser },
});

const directory = fs.mkdtempSync(path.join(os.tmpdir(), "material-imports-"));
after(() => fs.rmSync(directory, { recursive: true }));
fs.writeFileSync(
  path.join(directory, "close.component.html"),
  "<p>Text</p>\n<button mat-icon-button></button>\n",
);
const filename = path.join(directory, "close.component.ts");

const component = (imports, template) =>
  `@Component({ imports: [${imports}], template: \`${template}\` }) class C {}`;
const withTemplateFile = (imports) =>
  `@Component({ imports: [${imports}], templateUrl: "./close.component.html" }) class C {}`;

const missing = (attribute, directives, line = "1") => ({
  messageId: "missingImport",
  data: { attribute, directives, line, template: "the inline template" },
});

ruleTester.run(RULE_NAME, rule, {
  valid: [
    {
      name: "the directive is imported",
      code: component("MatIconButton", "<button mat-icon-button></button>"),
    },
    {
      name: "a module that exports the directive is imported",
      code: component(
        "MatButtonModule, MatDialogModule",
        "<h2 mat-dialog-title>Titel</h2><button mat-icon-button></button>",
      ),
    },
    {
      name: "the directive is imported under another name",
      code: `import { MatIconButton as IconButton } from "@angular/material/button"; ${component("IconButton", "<button mat-icon-button></button>")}`,
    },
    {
      name: "the alias that Angular Material has for the directive is imported",
      code: component("MatIconAnchor", "<a mat-icon-button></a>"),
    },
    {
      name: "the structural directive is imported",
      code: component("MatTableModule", "<th *matHeaderCellDef></th>"),
    },
    {
      name: "the attribute does not belong to Angular Material",
      code: component("", '<button type="button" zacOther></button>'),
    },
    {
      name: "the template file uses an imported directive",
      code: withTemplateFile("MatIconButton"),
      filename,
    },
    {
      name: "the class is not a component",
      code: "@Directive({ selector: '[zacOther]' }) class D {}",
    },
  ],
  invalid: [
    {
      name: "nothing is imported",
      code: '@Component({ template: "<button mat-icon-button></button>" }) class C {}',
      errors: [missing("mat-icon-button", "MatIconButton")],
    },
    {
      name: "only another directive of the same package is imported",
      code: component("MatButton", "<button mat-icon-button></button>"),
      errors: [missing("mat-icon-button", "MatIconButton")],
    },
    {
      name: "the attribute is inside a control flow block",
      code: component("", "@if (open()) {\n<h2 mat-dialog-title>Titel</h2>\n}"),
      errors: [missing("mat-dialog-title", "MatDialogTitle", "2")],
    },
    {
      name: "the structural directive is missing",
      code: component("", "<th *matHeaderCellDef></th>"),
      errors: [missing("matHeaderCellDef", "MatHeaderCellDef")],
    },
    {
      name: "the template file uses a directive that is missing",
      code: withTemplateFile(""),
      filename,
      errors: [
        {
          messageId: "missingImport",
          data: {
            attribute: "mat-icon-button",
            directives: "MatIconButton",
            line: "2",
            template: "close.component.html",
          },
        },
      ],
    },
  ],
});
