---
status: proposed
date: 2026-12-01
decision-makers: Team Genève
tags: [logging, privacy, detekt, backend]
---

# Allow free-text debug logging on a developer's machine only

## Context and Problem Statement

[ADR-0021](0021-log-only-typed-log-events-through-zaclogger.md) lets ZAC log only typed `LogEvent`s, so a developer
who wants to see a few values while debugging has to write an event class first, or use `println`, which the build
rejects as well. Developers want to log free text with values while they debug on their own machine, without that text
ever reaching a ZAC environment ([PZ-13571](https://dimpact.atlassian.net/browse/PZ-13571)).

## Decision Drivers

* A developer can log any value while debugging locally, in the same log as the other records.
* Free text never reaches a ZAC environment, so the guarantees of ADR-0021 hold for every committed line.

## Considered Options

* `ZacLogger.debug(message)` that detekt forbids in committed code
* Free-text logging at a level that is off in production, allowed in committed code
* No free text; use the debugger or a temporary `println`

## Decision Outcome

Chosen option: "`ZacLogger.debug(message)` that detekt forbids in committed code", because it is the only option that
gives free text locally and keeps it out of every environment.

* `ZacLogger.debug(message: String)` writes the text at `FINE`, which the local WildFly writes for `nl.info`.
* detekt's `ForbiddenMethodCall` fails on every call of `ZacLogger.debug`, so `./gradlew detekt` and CI fail until the
  call is removed. Running ZAC from the IDE does not run detekt, so the call works locally.
* All other logging stays as ADR-0021 describes; this decision only adds a local exception to it.

### Consequences

* Good, because a developer sees values in the same log, with the logger name, level and request ID.
* Good, because committed code still has no free text, so ADR-0021 still holds in every environment.
* Bad, because a developer has to remove the calls before committing; detekt reminds them.

### Confirmation

detekt's `ForbiddenMethodCall` on `nl.info.zac.log.ZacLogger.debug` in `config/detekt.yml`, which `./gradlew detekt`
and the CI build run.

## Pros and Cons of the Options

### `ZacLogger.debug(message)` that detekt forbids in committed code

* Good, because free text stays local.
* Bad, because the method exists in production code although no committed code may call it.

### Free-text logging at a level that is off in production, allowed in committed code

* Good, because a developer can keep a useful debug line.
* Bad, because whoever turns that level on to troubleshoot an environment gets free text, which can hold names and
  email addresses that the masking filter of
  [ADR-0022](0022-mask-personal-data-in-log-records-and-their-fields-with-a-wildfly-logging-filter.md) does not mask.

### No free text; use the debugger or a temporary `println`

* Good, because nothing changes.
* Bad, because a temporary `println` bypasses the log format, and the debugger does not show values over time.

## More Information

[ADR-0021](0021-log-only-typed-log-events-through-zaclogger.md) describes the typed log events; `docs/development/logging.md`
describes local debug logging.
