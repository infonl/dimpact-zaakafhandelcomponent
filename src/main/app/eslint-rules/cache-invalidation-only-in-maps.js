/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const RULE_NAME = "zac/cache-invalidation-only-in-maps";

const MAPS =
  "INVALIDATION_MAP (src/app/shared/http/invalidation-map.ts, ADR 0020) for a write in this tab, or SCREEN_EVENT_MAP (src/app/shared/http/screen-event-map.ts, ADR 0023) for a change elsewhere";

const INVALIDATING_METHODS = new Set([
  "invalidateQueries",
  "refetchQueries",
  "resetQueries",
  "removeQueries",
  "setQueriesData",
  "refetch",
  "setQueryDefaults",
  "setDefaultOptions",
]);

/** Methods of a query or of the query cache, reached through getQueryCache(). */
const QUERY_METHODS = new Set([
  "invalidate",
  "fetch",
  "reset",
  "setData",
  "setOptions",
  "clear",
  "remove",
  "cancel",
]);

/** A name that holds a query client, a query cache or a query, such as queryClient or window.__TANSTACK_QUERY_CLIENT__. */
const QUERY_NAME = /quer(y|ies)|tanstack/i;

/** Names of option objects that would make a read skip the cache, as a per-visit read once did. */
const NOT_CACHED_SPREADS = new Set(["LOAD_PER_VISIT", "NOT_CACHED"]);

const REFETCH_OPTIONS = new Set([
  "refetchInterval",
  "refetchIntervalInBackground",
  "refetchOnMount",
  "refetchOnReconnect",
  "refetchOnWindowFocus",
]);

const MAX_RESOLVE_DEPTH = 8;

function unwrap(node) {
  let current = node;
  while (
    current &&
    [
      "TSAsExpression",
      "TSSatisfiesExpression",
      "TSNonNullExpression",
      "TSTypeAssertion",
      "ChainExpression",
    ].includes(current.type)
  ) {
    current = current.expression;
  }
  return current;
}

function findVariable(scope, name) {
  for (let current = scope; current; current = current.upper) {
    const variable = current.set.get(name);
    if (variable) return variable;
  }
  return null;
}

/** The value a variable is declared with, when nothing assigns it another one. */
function initialValue(sourceCode, identifier) {
  const variable = findVariable(
    sourceCode.getScope(identifier),
    identifier.name,
  );
  const definition = variable?.defs.length === 1 ? variable.defs[0] : null;
  if (
    definition?.type !== "Variable" ||
    definition.node.id.type !== "Identifier" ||
    !definition.node.init
  )
    return null;
  const reassigned = variable.references.some(
    (reference) => reference.isWrite() && !reference.init,
  );
  return reassigned ? null : definition.node.init;
}

function staticString(sourceCode, node, depth = 0) {
  const value = unwrap(node);
  if (!value || depth > MAX_RESOLVE_DEPTH) return null;
  switch (value.type) {
    case "Literal":
      return typeof value.value === "string" ? value.value : null;
    case "TemplateLiteral": {
      let text = value.quasis[0].value.cooked;
      for (const [index, expression] of value.expressions.entries()) {
        const part = staticString(sourceCode, expression, depth + 1);
        if (part === null) return null;
        text += part + value.quasis[index + 1].value.cooked;
      }
      return text;
    }
    case "BinaryExpression": {
      if (value.operator !== "+") return null;
      const left = staticString(sourceCode, value.left, depth + 1);
      const right = staticString(sourceCode, value.right, depth + 1);
      return left === null || right === null ? null : left + right;
    }
    case "Identifier":
      return staticString(
        sourceCode,
        initialValue(sourceCode, value),
        depth + 1,
      );
    default:
      return null;
  }
}

/** The name of a property or a member, also when it is computed from constants. */
function propertyName(sourceCode, key, computed) {
  if (!computed && key.type === "Identifier") return key.name;
  return staticString(sourceCode, key);
}

function staticNumber(sourceCode, node, depth = 0) {
  const value = unwrap(node);
  if (!value || depth > MAX_RESOLVE_DEPTH) return null;
  switch (value.type) {
    case "Literal":
      return typeof value.value === "number" ? value.value : null;
    case "UnaryExpression": {
      const operand = staticNumber(sourceCode, value.argument, depth + 1);
      if (operand === null) return null;
      if (value.operator === "-") return -operand;
      return value.operator === "+" ? operand : null;
    }
    case "Identifier":
      return staticNumber(
        sourceCode,
        initialValue(sourceCode, value),
        depth + 1,
      );
    default:
      return null;
  }
}

/** 0, a negative number, StaleTimes.Instant, or a function that returns one of them whatever the query. */
function isNotCached(sourceCode, node, depth = 0) {
  const value = unwrap(node);
  if (!value || depth > MAX_RESOLVE_DEPTH) return false;
  const number = staticNumber(sourceCode, value);
  if (number !== null) return number <= 0;
  switch (value.type) {
    case "MemberExpression":
      return (
        propertyName(sourceCode, value.property, value.computed) === "Instant"
      );
    case "ArrowFunctionExpression":
      return (
        value.body.type !== "BlockStatement" &&
        isNotCached(sourceCode, value.body, depth + 1)
      );
    case "Identifier":
      return isNotCached(
        sourceCode,
        initialValue(sourceCode, value),
        depth + 1,
      );
    default:
      return false;
  }
}

/** The name of what a call or a member is called on, to recognise a query client or a query cache. */
function receiverName(sourceCode, node) {
  const value = unwrap(node);
  switch (value?.type) {
    case "Identifier":
      return value.name;
    case "MemberExpression":
      return propertyName(sourceCode, value.property, value.computed);
    case "CallExpression":
      return receiverName(sourceCode, value.callee);
    default:
      return null;
  }
}

/** Whether a value comes from getQueryCache(), directly, through a variable or as the parameter of a callback on it. */
function comesFromQueryCache(sourceCode, node, depth = 0) {
  const value = unwrap(node);
  if (!value || depth > MAX_RESOLVE_DEPTH) return false;
  switch (value.type) {
    case "CallExpression":
      return comesFromQueryCache(sourceCode, value.callee, depth + 1);
    case "MemberExpression":
      return (
        propertyName(sourceCode, value.property, value.computed) ===
          "getQueryCache" ||
        comesFromQueryCache(sourceCode, value.object, depth + 1)
      );
    case "Identifier": {
      const variable = findVariable(sourceCode.getScope(value), value.name);
      const definition = variable?.defs[0];
      if (definition?.type === "Variable")
        return comesFromQueryCache(sourceCode, definition.node.init, depth + 1);
      if (definition?.type === "Parameter") {
        const callback = definition.node;
        const call = callback.parent;
        return (
          call?.type === "CallExpression" &&
          call.arguments.includes(callback) &&
          call.callee.type === "MemberExpression" &&
          comesFromQueryCache(sourceCode, call.callee.object, depth + 1)
        );
      }
      return false;
    }
    default:
      return false;
  }
}

const DISABLE_DIRECTIVE =
  /^\s*eslint-disable(?:-next-line|-line)?(?:\s+([^]*?))?\s*(?:--[^]*)?$/;

const CONFIG_COMMENT = /^\s*eslint\s+([^]*?)\s*(?:--[^]*)?$/;

/** A directive that names this rule, or that names no rule and so disables every rule. */
function disablesThisRule(comment) {
  const directive = DISABLE_DIRECTIVE.exec(comment.value);
  if (!directive) return false;
  const rules = directive[1]?.trim();
  return !rules || rules.split(/\s*,\s*/).includes(RULE_NAME);
}

/**
 * A configuration comment that sets this rule. One that turns it off also stops this rule, so the test of the rule
 * also looks for these comments in the source.
 */
function configuresThisRule(comment) {
  const configuration = CONFIG_COMMENT.exec(comment.value);
  return !!configuration && configuration[1].includes(RULE_NAME);
}

/** @type {import("eslint").Rule.RuleModule} */
const cacheInvalidationOnlyInMaps = {
  meta: {
    type: "problem",
    docs: {
      description:
        "Invalidate the TanStack Query cache only through INVALIDATION_MAP and SCREEN_EVENT_MAP",
    },
    schema: [],
    messages: {
      method: `Do not call {{name}}() here. Declare what a change invalidates in ${MAPS}.`,
      option: `Do not set {{name}} on a query. The cache follows changes through ${MAPS}, not through refetching on a timer or an event of the browser.`,
      notCached: `Do not set a {{name}} of 0 or less on a query. A read stays cached and ${MAPS} keep it current; a request that changes something on the server is a mutation.`,
      notCachedSpread: `Do not spread {{name}} into a query. A read stays cached and ${MAPS} keep it current; a request that changes something on the server is a mutation.`,
      disable: `Do not disable ${RULE_NAME}. Move the invalidation into ${MAPS}.`,
      computed: `Do not call a method of a query client or a query cache by a computed name. Declare what a change invalidates in ${MAPS}.`,
      queryMethod: `Do not call {{name}}() on a query or the query cache. Declare what a change invalidates in ${MAPS}.`,
    },
  },
  create(context) {
    const sourceCode = context.sourceCode;

    function checkProperty(node, key, computed, receiver) {
      const name = propertyName(sourceCode, key, computed);
      if (name && INVALIDATING_METHODS.has(name)) {
        context.report({ node, messageId: "method", data: { name } });
      } else if (
        name === null &&
        receiver &&
        isCalled(node) &&
        isQueryName(receiver)
      ) {
        context.report({ node, messageId: "computed" });
      }
    }

    /** A member that is called, directly or through call(), apply() or bind(). */
    function isCalled(node) {
      const parent = node.parent;
      if (parent.type === "CallExpression") return parent.callee === node;
      return (
        parent.type === "MemberExpression" &&
        parent.object === node &&
        ["call", "apply", "bind"].includes(
          propertyName(sourceCode, parent.property, parent.computed),
        )
      );
    }

    function isQueryName(node) {
      const name = receiverName(sourceCode, node);
      return !!name && QUERY_NAME.test(name);
    }

    function isSpreadNotCached(argument, depth = 0) {
      const value = unwrap(argument);
      if (value?.type !== "Identifier" || depth > MAX_RESOLVE_DEPTH)
        return null;
      if (NOT_CACHED_SPREADS.has(value.name)) return value.name;
      return isSpreadNotCached(initialValue(sourceCode, value), depth + 1)
        ? value.name
        : null;
    }

    return {
      Program() {
        for (const comment of sourceCode.getAllComments()) {
          if (disablesThisRule(comment) || configuresThisRule(comment)) {
            // reported at the start of the file, where no directive in the file can reach it
            context.report({
              loc: { line: 1, column: 0 },
              messageId: "disable",
            });
          }
        }
      },
      MemberExpression(node) {
        checkProperty(node, node.property, node.computed, node.object);
        const name = propertyName(sourceCode, node.property, node.computed);
        if (
          name &&
          QUERY_METHODS.has(name) &&
          (comesFromQueryCache(sourceCode, node.object) ||
            (name === "clear" && isQueryName(node.object)))
        ) {
          context.report({ node, messageId: "queryMethod", data: { name } });
        }
      },
      CallExpression(node) {
        const callee = unwrap(node.callee);
        if (
          callee.type === "MemberExpression" &&
          receiverName(sourceCode, callee.object) === "Reflect" &&
          propertyName(sourceCode, callee.property, callee.computed) ===
            "get" &&
          node.arguments.length >= 2
        ) {
          checkProperty(node, node.arguments[1], true, node.arguments[0]);
        }
      },
      ObjectPattern(node) {
        for (const property of node.properties) {
          if (property.type === "Property")
            checkProperty(property, property.key, property.computed);
        }
      },
      "ObjectExpression > Property"(node) {
        const name = propertyName(sourceCode, node.key, node.computed);
        if (name && REFETCH_OPTIONS.has(name)) {
          context.report({ node, messageId: "option", data: { name } });
        }
        if (
          (name === "gcTime" || name === "staleTime") &&
          isNotCached(sourceCode, node.value)
        ) {
          context.report({ node, messageId: "notCached", data: { name } });
        }
      },
      "ObjectExpression > SpreadElement"(node) {
        const name = isSpreadNotCached(node.argument);
        if (name) {
          context.report({
            node,
            messageId: "notCachedSpread",
            data: { name },
          });
        }
      },
    };
  },
};

module.exports = {
  RULE_NAME,
  plugin: {
    meta: { name: "zac" },
    rules: { "cache-invalidation-only-in-maps": cacheInvalidationOnlyInMaps },
  },
};
