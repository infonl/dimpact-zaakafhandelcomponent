---
status: proposed
date: 2026-11-30
decision-makers: Team Genève
tags: [bpmn, flowable, security]
---

# Run only the BPMN elements, delegates and expressions that ZAC supports

## Context and Problem Statement

A beheerder uploads BPMN process definitions, and the embedded Flowable engine runs them with the rights of ZAC.
Flowable supports service tasks that run shell commands, scripts or HTTP calls, any class on the class path, and
expressions that call any method of any object, also `getClass()`. A process definition could therefore run
commands on the server and read the secrets of ZAC ([PZ-13637](https://dimpact.atlassian.net/browse/PZ-13637),
GHSA-3cw7-wfj9-q5cr). Which parts of BPMN does ZAC accept, and where does it enforce that?

## Decision Drivers

* An uploaded process definition must not run code that ZAC does not provide, also not through an expression.
* A beheerder must see at upload which element is not supported, and why.
* Each rule must be defined in one place.
* The BPMN models that ZAC documents and tests must keep working without changes.

## Considered Options

* An allowlist at upload, and the expression rules also in the process engine
* An allowlist at upload only
* An allowlist at upload and every rule also in the process engine

## Decision Outcome

Chosen option: "An allowlist at upload, and the expression rules also in the process engine", because it rejects
everything at upload, while only the expression rules, which a static check cannot fully decide, run twice.

`BpmnModelValidator` rejects an upload with an element, delegate class or listener that ZAC does not support.
`BpmnExpressionPolicy` defines which members an expression may use. `BpmnExpressionValidator` applies it to every
expression at upload, and `AllowlistBeanELResolver` applies it when the process engine evaluates an expression.
An expression may call a fixed set of string and number methods, such as `toUpperCase()` and `setScale(2, 4)`. At
upload only the method name is checked, because the type of a process variable is not known there. The process
engine also checks that the object is a string or a number.

### Consequences

* Good, because an upload names each part that is not supported, with the reason.
* Good, because no expression can reach a class, also when its member name is computed at run time.
* Bad, because an upload with a string method on a process variable that is not a string passes, and fails only
  when the process runs.
* Bad, because `matches`, `replaceAll` and `split` take a regular expression, so a badly written one can keep a
  process-engine thread busy for a long time.
* Bad, because a new ZAC delegate or BPMN element must be added to `BpmnModelValidator` before a process definition
  can use it.
* Bad, because a process definition that was uploaded before this check can still run an element that is not
  supported. That includes a condition with a `language`, which Flowable runs as a script, without the expression
  rules of the process engine.

### Confirmation

Unit tests check the upload against the BPMN models in the repository and against unsupported parts, and evaluate
expressions with `AllowlistBeanELResolver` in the Flowable expression manager. An integration test uploads a process
definition with a shell task.

## Pros and Cons of the Options

### An allowlist at upload, and the expression rules also in the process engine

* Good, because the one rule that a static check cannot fully decide is also checked at run time.
* Bad, because process definitions that are already deployed are only covered for expressions.

### An allowlist at upload only

* Good, because every rule runs once.
* Bad, because an expression such as `variable[name]` with a computed name can reach a class at run time.

### An allowlist at upload and every rule also in the process engine

* Good, because process definitions that are already deployed are covered too.
* Bad, because it duplicates the element and listener rules in a parse handler and a listener factory.

## More Information

* [BPMN guide: allowed elements and expressions](../../manuals/bpmn-guide/README.md#allowed-elements-and-expressions)
