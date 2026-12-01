---
status: proposed
date: 2026-11-30
decision-makers: Team Genève
tags: [logging, privacy, detekt, build, backend]
---

# Check the conventions of log events with ZAC Detekt rules

## Context and Problem Statement

[ADR-0021](0021-log-only-typed-log-events-through-zaclogger.md) lets ZAC log only typed `LogEvent`s. Two of its
conventions had no automatic check: a `LogEvent` gets its description as a constructor argument, so a subclass could
still pass a string template with values, and a field of a shared concept must use the standard name of
`LogFieldNames`, which a unit test only checked against a fixed list of known synonyms. The review had to catch the
rest ([PZ-13571](https://dimpact.atlassian.net/browse/PZ-13571)).

## Decision Drivers

* A value in a description bypasses the typed fields, and with them the masking of `@Redacted` fields.
* Operators filter on one field name per concept, so every spelling of it splits their queries.
* A developer should see the mistake when the build checks the code, not in the review.

## Considered Options

* ZAC Detekt rules that use the type information of the Kotlin Analysis API
* ZAC Detekt rules on the syntax only
* More ArchUnit and unit tests on the compiled classes

## Decision Outcome

Chosen option: "ZAC Detekt rules that use the type information of the Kotlin Analysis API", because only type
information recognises `: ZaakEvent("…")` as a log event, and a compiled class no longer shows whether its
description was a string template.

* The rules live in the source set `detektRules` and run as a Detekt plugin in `./gradlew detekt`; their tests live in
  `detektRulesTest` and run with `./gradlew test`.
* `LogEventDescriptionNotFixedText` reports a description of a log event that is not a literal: a string template, a
  constant, a variable or a function call. Concatenated literals are fixed text. An abstract or sealed event may pass
  on the description of its subclasses, whose descriptions the rule checks where they pass them.
* `NonStandardLogFieldName` reports a field of a log event that spells a standard field name of `LogFieldNames`
  differently, or that names a ZAC concept with a key, such as `zaakNr`, that `LogFieldNames` does not have. It reads
  the standard names from `LogFieldNames` itself.
* `LogFieldNamesTest` keeps its list of synonyms that are no concept with a key, such as `username` or `duration`.

### Consequences

* Good, because the build fails on a value in a description and on a new spelling of a shared field name.
* Good, because a new standard field name for a concept the rule knows only needs a constant in `LogFieldNames`.
* Bad, because a new concept, such as `besluit`, also has to be added to the list of concepts in
  `NonStandardLogFieldName` before the rule checks its fields.
* Bad, because the Detekt plugin of IntelliJ runs without type information and does not run these rules; a developer
  sees them in `./gradlew detekt`.
* Bad, because the rules use the Analysis API of the Detekt 2.0 alpha, which may change in a later Detekt version.

### Confirmation

The Detekt rules `LogEventDescriptionNotFixedText` and `NonStandardLogFieldName` check this decision in
`./gradlew detekt`; their unit tests in `src/detektRulesTest` run with `./gradlew test`.

## Pros and Cons of the Options

### ZAC Detekt rules that use the type information of the Kotlin Analysis API

* Good, because it recognises every subclass of `LogEvent`, also through a sealed event in another file.
* Bad, because it does not run in the IDE.

### ZAC Detekt rules on the syntax only

* Good, because it also runs in the Detekt plugin of IntelliJ.
* Bad, because it cannot tell which classes are log events and has to guess from their names.

### More ArchUnit and unit tests on the compiled classes

* Good, because it needs no Detekt plugin.
* Bad, because the compiled class no longer shows whether a description was a string template.

## More Information

[ADR-0021](0021-log-only-typed-log-events-through-zaclogger.md) describes the log events and their conventions.
