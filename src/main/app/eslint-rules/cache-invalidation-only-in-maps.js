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
]);

/** Names of option objects that would make a read skip the cache, as a per-visit read once did. */
const NOT_CACHED_SPREADS = new Set(["LOAD_PER_VISIT", "NOT_CACHED"]);

const REFETCH_OPTIONS = new Set([
  "refetchInterval",
  "refetchIntervalInBackground",
  "refetchOnMount",
  "refetchOnReconnect",
  "refetchOnWindowFocus",
]);

function staticName(node, computed) {
  if (!node) return null;
  if (!computed && node.type === "Identifier") return node.name;
  if (node.type === "Literal" && typeof node.value === "string")
    return node.value;
  if (node.type === "TemplateLiteral" && node.expressions.length === 0)
    return node.quasis[0].value.cooked;
  return null;
}

function isZero(node) {
  return (
    (node.type === "Literal" && node.value === 0) ||
    (node.type === "MemberExpression" &&
      staticName(node.property, node.computed) === "Instant")
  );
}

const DISABLE_DIRECTIVE =
  /^\s*eslint-disable(?:-next-line|-line)?(?:\s+([^]*?))?\s*(?:--[^]*)?$/;

/** A directive that names this rule, or that names no rule and so disables every rule. */
function disablesThisRule(comment) {
  const directive = DISABLE_DIRECTIVE.exec(comment.value);
  if (!directive) return false;
  const rules = directive[1]?.trim();
  return !rules || rules.split(/\s*,\s*/).includes(RULE_NAME);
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
      notCached: `Do not set a {{name}} of 0 on a query. A read stays cached and ${MAPS} keep it current; a request that changes something on the server is a mutation.`,
      notCachedSpread: `Do not spread {{name}} into a query. A read stays cached and ${MAPS} keep it current; a request that changes something on the server is a mutation.`,
      disable: `Do not disable ${RULE_NAME}. Move the invalidation into ${MAPS}.`,
    },
  },
  create(context) {
    const sourceCode = context.sourceCode;

    function checkProperty(node, key, computed) {
      const name = staticName(key, computed);
      if (name && INVALIDATING_METHODS.has(name)) {
        context.report({ node, messageId: "method", data: { name } });
      }
    }

    return {
      Program() {
        for (const comment of sourceCode.getAllComments()) {
          if (disablesThisRule(comment)) {
            // reported at the start of the file, where no directive in the file can reach it
            context.report({
              loc: { line: 1, column: 0 },
              messageId: "disable",
            });
          }
        }
      },
      MemberExpression(node) {
        checkProperty(node, node.property, node.computed);
      },
      ObjectPattern(node) {
        for (const property of node.properties) {
          if (property.type === "Property")
            checkProperty(property, property.key, property.computed);
        }
      },
      "ObjectExpression > Property"(node) {
        const name = staticName(node.key, node.computed);
        if (name && REFETCH_OPTIONS.has(name)) {
          context.report({ node, messageId: "option", data: { name } });
        }
        if ((name === "gcTime" || name === "staleTime") && isZero(node.value)) {
          context.report({ node, messageId: "notCached", data: { name } });
        }
      },
      "ObjectExpression > SpreadElement"(node) {
        if (
          node.argument.type === "Identifier" &&
          NOT_CACHED_SPREADS.has(node.argument.name)
        ) {
          context.report({
            node,
            messageId: "notCachedSpread",
            data: { name: node.argument.name },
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
