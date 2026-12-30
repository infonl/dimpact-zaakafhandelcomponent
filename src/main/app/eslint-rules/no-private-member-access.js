/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const ts = require("typescript");

const RULE_NAME = "zac/no-private-member-access";

const WIDENING_CASTS = new Set([
  "TSUnknownKeyword",
  "TSAnyKeyword",
  "TSNeverKeyword",
]);

const isHidden = (symbol) =>
  symbol?.declarations?.some(
    (declaration) =>
      ts.getCombinedModifierFlags(declaration) &
      (ts.ModifierFlags.Private | ts.ModifierFlags.Protected),
  ) ?? false;

/** TypeScript allows `component["name"]`, `Component["name"]` and a cast to reach a member that is not public. */
const noPrivateMemberAccess = {
  meta: {
    type: "problem",
    docs: {
      description:
        "Disallow reading a private or protected member from outside its class",
    },
    schema: [],
    messages: {
      privateMember:
        "'{{name}}' is not public. Use what other code or a user can see: the screen, the request that is sent, a public method or an output. Do not make it public only for a test.",
      privateMemberCast:
        "This cast reaches members of {{owner}} that are not public. Use what other code or a user can see: the screen, the request that is sent, a public method or an output.",
    },
  },
  create(context) {
    const services = context.sourceCode.parserServices;
    const checker = services.program.getTypeChecker();

    const parts = (type) => {
      const present = checker.getNonNullableType(type);
      return (present.isUnion() ? present.types : [present]).map((part) =>
        checker.getApparentType(part),
      );
    };

    const hiddenMember = (type, name) =>
      parts(type)
        .map((part) => checker.getPropertyOfType(part, name))
        .find(isHidden);

    const isInsideClassWith = (node, member) => {
      for (let parent = node.parent; parent; parent = parent.parent) {
        if (!["ClassDeclaration", "ClassExpression"].includes(parent.type))
          continue;
        const classNode = services.esTreeNodeToTSNodeMap.get(parent);
        const symbol = checker.getSymbolAtLocation(classNode.name ?? classNode);
        const types = [
          checker.getTypeAtLocation(classNode),
          ...(symbol ? [checker.getTypeOfSymbol(symbol)] : []),
        ];
        const isOwn = types.some(
          (type) =>
            checker.getPropertyOfType(type, member.name)?.declarations?.[0] ===
            member.declarations[0],
        );
        if (isOwn) return true;
      }
      return false;
    };

    const reportMember = (node, objectType, nameType) => {
      const names = (nameType.isUnion() ? nameType.types : [nameType]).filter(
        (type) => type.isStringLiteral(),
      );
      for (const { value } of names) {
        const member = hiddenMember(objectType, value);
        if (!member || isInsideClassWith(node, member)) continue;
        context.report({
          node,
          messageId: "privateMember",
          data: { name: value },
        });
      }
    };

    return {
      "MemberExpression[computed=true]"(node) {
        reportMember(
          node.property,
          services.getTypeAtLocation(node.object),
          services.getTypeAtLocation(node.property),
        );
      },
      TSIndexedAccessType(node) {
        reportMember(
          node.indexType,
          services.getTypeAtLocation(node.objectType),
          services.getTypeAtLocation(node.indexType),
        );
      },
      TSAsExpression(node) {
        const inner = node.expression;
        if (
          inner.type !== "TSAsExpression" ||
          !WIDENING_CASTS.has(inner.typeAnnotation.type)
        )
          return;

        const source = services.getTypeAtLocation(inner.expression);
        const target = services.getTypeAtLocation(node);
        const reachesMember = checker
          .getPropertiesOfType(target)
          .some(
            (property) =>
              !isHidden(property) && hiddenMember(source, property.name),
          );
        const reachesAnyMember =
          checker.getIndexInfoOfType(target, ts.IndexKind.String) &&
          parts(source).some((part) =>
            checker.getPropertiesOfType(part).some(isHidden),
          );
        if (!reachesMember && !reachesAnyMember) return;

        context.report({
          node,
          messageId: "privateMemberCast",
          data: { owner: checker.typeToString(source) },
        });
      },
      "CallExpression[callee.property.name='spyOn'] > TSAsExpression.arguments:nth-child(2) > Literal"(
        node,
      ) {
        const [spied] = node.parent.parent.arguments;
        const member = hiddenMember(
          services.getTypeAtLocation(spied),
          String(node.value),
        );
        if (!member) return;
        context.report({
          node,
          messageId: "privateMember",
          data: { name: String(node.value) },
        });
      },
    };
  },
};

module.exports = { RULE_NAME, rule: noPrivateMemberAccess };
