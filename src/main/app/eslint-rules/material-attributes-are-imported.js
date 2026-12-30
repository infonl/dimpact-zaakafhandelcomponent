/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const fs = require("node:fs");
const path = require("node:path");
const {
  CssSelector,
  SelectorMatcher,
  TmplAstRecursiveVisitor,
  TmplAstTextAttribute,
  parseTemplate,
  tmplAstVisitAll,
} = require("@angular-eslint/bundled-angular-compiler");

const RULE_NAME = "zac/material-attributes-are-imported";

const DIRECTIVE_DECLARATION =
  /ɵɵ(?:Directive|Component)Declaration<(\w+)(?:<[^>]*>)?, "([^"]*)"/g;
const MODULE_DECLARATION = /ɵɵNgModuleDeclaration<(\w+), .*, \[([^[\]]*)\]>;/g;
const ALIAS_DECLARATION = /declare const (\w+): typeof (\w+);/g;
const EXPORTED_CLASS = /typeof (?:[\w$]+\.)?(\w+)/g;

function readDeclarations(packageName) {
  const directory = path.join(
    path.dirname(require.resolve(`${packageName}/package.json`)),
    "types",
  );
  return fs
    .readdirSync(directory)
    .filter((file) => file.endsWith(".d.ts") && !file.includes("testing"))
    .map((file) => fs.readFileSync(path.join(directory, file), "utf8"))
    .join("\n");
}

/** The selectors, modules and aliases as the installed version of Angular Material and the CDK declares them. */
function readMaterialLibrary() {
  const declarations = ["@angular/material", "@angular/cdk"]
    .map(readDeclarations)
    .join("\n");
  const matcher = new SelectorMatcher();
  for (const [, directive, selector] of declarations.matchAll(
    DIRECTIVE_DECLARATION,
  )) {
    matcher.addSelectables(CssSelector.parse(selector.trim()), directive);
  }
  const provides = new Map([
    ...[...declarations.matchAll(MODULE_DECLARATION)].map(
      ([, moduleName, exported]) => [
        moduleName,
        [...exported.matchAll(EXPORTED_CLASS)].map(([, name]) => name),
      ],
    ),
    ...[...declarations.matchAll(ALIAS_DECLARATION)].map(
      ([, alias, directive]) => [alias, [directive]],
    ),
  ]);
  return { matcher, provides };
}

let materialLibrary;
const getMaterialLibrary = () => (materialLibrary ??= readMaterialLibrary());

function withProvided(names, provides) {
  const available = new Set();
  const add = (name) => {
    if (available.has(name)) return;
    available.add(name);
    provides.get(name)?.forEach(add);
  };
  names.forEach(add);
  return available;
}

/** The attributes without a binding: the compiler itself rejects a binding that no directive declares. */
function findMaterialAttributes(template, matcher) {
  const found = [];
  const inspect = (elementName, attributes) => {
    const element = new CssSelector();
    element.setElement(elementName);
    for (const { name, value } of attributes) {
      element.addAttribute(name, typeof value === "string" ? value : "");
    }
    const directivesByAttribute = new Map();
    matcher.match(element, (selector, directive) => {
      for (let index = 0; index < selector.attrs.length; index += 2) {
        const name = selector.attrs[index];
        directivesByAttribute.set(name, [
          ...(directivesByAttribute.get(name) ?? []),
          directive,
        ]);
      }
    });
    for (const attribute of attributes) {
      const directives = directivesByAttribute.get(attribute.name);
      if (attribute instanceof TmplAstTextAttribute && directives) {
        found.push({
          attribute: attribute.name,
          directives,
          line: attribute.sourceSpan.start.line + 1,
        });
      }
    }
  };

  class Visitor extends TmplAstRecursiveVisitor {
    visitElement(element) {
      inspect(element.name, [...element.attributes, ...element.inputs]);
      super.visitElement(element);
    }
    visitTemplate(node) {
      inspect("ng-template", [
        ...node.attributes,
        ...node.inputs,
        ...node.templateAttrs,
      ]);
      super.visitTemplate(node);
    }
  }
  tmplAstVisitAll(new Visitor(), parseTemplate(template, "").nodes);
  return found;
}

function findProperty(object, name) {
  return object.properties.find(
    (property) =>
      property.type === "Property" &&
      !property.computed &&
      property.key.name === name,
  );
}

function staticText(node) {
  if (node?.type === "Literal") return String(node.value);
  if (node?.type === "TemplateLiteral" && node.expressions.length === 0)
    return node.quasis[0].value.cooked;
  return null;
}

/** @type {import("eslint").Rule.RuleModule} */
const materialAttributesAreImported = {
  meta: {
    type: "problem",
    docs: {
      description:
        "Requires a component to import the Angular Material directive of every attribute in its template, because the compiler ignores an attribute that no imported directive selects.",
    },
    schema: [],
    messages: {
      missingImport:
        "`{{attribute}}` on line {{line}} of {{template}} does nothing. Add {{directives}}, or the module that exports it, to the imports of this component.",
    },
  },
  create(context) {
    const originalNames = new Map();

    function readTemplate(metadata) {
      const inline = staticText(findProperty(metadata, "template")?.value);
      if (inline !== null)
        return { name: "the inline template", content: inline };
      const url = staticText(findProperty(metadata, "templateUrl")?.value);
      if (url === null) return null;
      const file = path.resolve(path.dirname(context.filename), url);
      return {
        name: path.basename(file),
        content: fs.readFileSync(file, "utf8"),
      };
    }

    return {
      ImportSpecifier(node) {
        originalNames.set(node.local.name, node.imported.name);
      },
      "Decorator[expression.callee.name='Component'] > CallExpression > ObjectExpression"(
        metadata,
      ) {
        const template = readTemplate(metadata);
        if (!template) return;

        const imports = findProperty(metadata, "imports");
        const importedNodes = imports?.value.elements ?? [];
        const { matcher, provides } = getMaterialLibrary();
        const available = withProvided(
          importedNodes
            .filter((node) => node.type === "Identifier")
            .map(({ name }) => originalNames.get(name) ?? name),
          provides,
        );

        for (const { attribute, directives, line } of findMaterialAttributes(
          template.content,
          matcher,
        )) {
          if (directives.some((directive) => available.has(directive)))
            continue;
          context.report({
            node: imports ?? metadata,
            messageId: "missingImport",
            data: {
              attribute,
              line: String(line),
              template: template.name,
              directives: [...new Set(directives)].join(" or "),
            },
          });
        }
      },
    };
  },
};

module.exports = { RULE_NAME, rule: materialAttributesAreImported };
