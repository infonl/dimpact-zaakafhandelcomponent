/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const RULE_NAME = "zac/mutation-callbacks-own-component-state";

const CALLBACKS = new Set(["onMutate", "onSuccess", "onError", "onSettled"]);

/**
 * Effects outside the component: they belong in the service, through ZacQueryClient.withEffects, so every caller
 * of the write gets them and a component's own callback cannot remove them.
 */
const PLATFORM_METHODS = new Set([
  "openSnackbar",
  "openSnackbarError",
  "openSnackbarAction",
  "downloadBlobResponse",
  "navigate",
  "navigateByUrl",
  "foutAfhandelen",
  "setLoading",
]);

/** The ZacQueryClient methods that build the options of a write. */
const WRITE_BUILDERS = new Set(["POST", "PUT", "PATCH", "DELETE"]);

function unwrap(node) {
  let current = node;
  while (
    current &&
    [
      "TSAsExpression",
      "TSSatisfiesExpression",
      "TSNonNullExpression",
      "ChainExpression",
    ].includes(current.type)
  ) {
    current = current.expression;
  }
  return current;
}

function memberName(node) {
  const callee = unwrap(node);
  if (callee?.type !== "MemberExpression") return null;
  if (!callee.computed && callee.property.type === "Identifier")
    return callee.property.name;
  if (callee.property.type === "Literal") return String(callee.property.value);
  return null;
}

function calleeName(call) {
  const callee = unwrap(call.callee);
  if (callee.type === "Identifier") return callee.name;
  return memberName(callee);
}

function propertyName(property) {
  if (property.type !== "Property") return null;
  if (!property.computed && property.key.type === "Identifier")
    return property.key.name;
  if (property.key.type === "Literal") return String(property.key.value);
  return null;
}

/** The object literal that an options argument such as `() => ({ ... })` returns. */
function returnedObject(node) {
  const value = unwrap(node);
  if (!value) return null;
  if (value.type === "ObjectExpression") return value;
  if (
    value.type !== "ArrowFunctionExpression" &&
    value.type !== "FunctionExpression"
  )
    return null;
  if (value.body.type !== "BlockStatement") return returnedObject(value.body);
  const returns = value.body.body.filter(
    (statement) => statement.type === "ReturnStatement",
  );
  return returns.length === 1 ? returnedObject(returns[0].argument) : null;
}

function isWriteOptions(object) {
  return object.properties.some((property) => {
    if (property.type === "SpreadElement") {
      const argument = unwrap(property.argument);
      return (
        argument.type === "CallExpression" &&
        WRITE_BUILDERS.has(calleeName(argument) ?? "")
      );
    }
    const name = propertyName(property);
    return name === "mutationFn" || name === "mutationKey";
  });
}

function callbacksOf(object) {
  return object.properties.filter((property) =>
    CALLBACKS.has(propertyName(property) ?? ""),
  );
}

/** @type {import("eslint").Rule.RuleModule} */
const mutationCallbacksOwnComponentState = {
  meta: {
    type: "problem",
    docs: {
      description:
        "Keeps the callbacks of a mutation in a component to the component's own state, and the effects of a write in its service (ADR 0027).",
    },
    schema: [],
    messages: {
      platformEffect:
        "`{{name}}` in a callback of injectMutation is an effect outside the component. Add it to the service with ZacQueryClient.withEffects (ADR 0027).",
      windowOpen:
        "`window.open` in a callback of injectMutation is an effect outside the component. Add it to the service with ZacQueryClient.withEffects (ADR 0027).",
      manualLoading:
        "Do not track the loading state of a write in a callback. Derive it from mutation.isPending(), for example `effect(() => (dialogRef.disableClose = mutation.isPending()))`, or rely on the global indicator (ADR 0027).",
      mutateCallbacks:
        "Give `{{name}}` only the variables. Put the reactions of the component in the options of injectMutation, so they also run when the component's own state needs them (ADR 0027).",
      mutateAsyncChain:
        "Do not chain `.{{name}}` on mutateAsync. Put the reaction in the options of injectMutation, or hand the mutation to a dialog with dialogWrite (ADR 0027).",
      serviceCallback:
        "`{{name}}` in the options of a write in a service is removed by the `{{name}}` of any component that spreads them. Add the effect with ZacQueryClient.withEffects (ADR 0027).",
    },
  },
  create(context) {
    const isService = /\.service\.ts$/.test(context.filename);

    function checkCallbackBody(callback) {
      const visit = (node) => {
        if (!node || typeof node.type !== "string") return;
        if (node.type === "CallExpression") {
          const name = calleeName(node);
          const callee = unwrap(node.callee);
          if (name && PLATFORM_METHODS.has(name)) {
            context.report({
              node,
              messageId: "platformEffect",
              data: { name },
            });
          } else if (
            name === "open" &&
            callee.type === "MemberExpression" &&
            unwrap(callee.object).type === "Identifier" &&
            unwrap(callee.object).name === "window"
          ) {
            context.report({ node, messageId: "windowOpen" });
          } else if (
            name === "set" &&
            /loading/i.test(memberName(callee.object) ?? "")
          ) {
            context.report({ node, messageId: "manualLoading" });
          }
        }
        if (
          node.type === "AssignmentExpression" &&
          memberName(node.left) === "disableClose"
        ) {
          context.report({ node, messageId: "manualLoading" });
        }
        for (const key of Object.keys(node)) {
          if (key === "parent") continue;
          const child = node[key];
          if (Array.isArray(child)) child.forEach(visit);
          else if (child && typeof child.type === "string") visit(child);
        }
      };
      visit(callback.value);
    }

    return {
      CallExpression(node) {
        const name = calleeName(node);

        if (name === "injectMutation" && node.arguments.length > 0) {
          const options = returnedObject(node.arguments[0]);
          if (options) callbacksOf(options).forEach(checkCallbackBody);
          return;
        }

        if (
          (name === "mutate" || name === "mutateAsync") &&
          unwrap(node.callee).type === "MemberExpression" &&
          node.arguments.length > 1
        ) {
          context.report({
            node,
            messageId: "mutateCallbacks",
            data: { name },
          });
          return;
        }

        if (
          ["then", "catch", "finally"].includes(name ?? "") &&
          unwrap(node.callee).type === "MemberExpression"
        ) {
          const receiver = unwrap(unwrap(node.callee).object);
          if (
            receiver.type === "CallExpression" &&
            calleeName(receiver) === "mutateAsync"
          ) {
            context.report({
              node,
              messageId: "mutateAsyncChain",
              data: { name },
            });
          }
        }
      },
      ObjectExpression(node) {
        if (!isService || !isWriteOptions(node)) return;
        for (const callback of callbacksOf(node)) {
          context.report({
            node: callback,
            messageId: "serviceCallback",
            data: { name: propertyName(callback) },
          });
        }
      },
    };
  },
};

module.exports = {
  RULE_NAME,
  rule: mutationCallbacksOwnComponentState,
};
