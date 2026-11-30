---
status: accepted
date: 2026-11-30
decision-makers: Team Genève
tags: [backend, rest, error-handling, logging]
---

# Answer a setup gap that ZAC finds before it acts on a zaaktype with 409

## Context and Problem Statement

The spec `configuration-error-classification` requires that an exception that no caller-supplied input can cause,
only an admin or deployment configuration gap, is answered with HTTP 500 and logged at `Level.SEVERE`. On `main`,
`RestExceptionMapper` already answers a `ZacSetupException` with HTTP 409 and logs it at `Level.WARNING`. Its
documentation says that it indicates a problem in the setup of ZAC that functional administrators typically solve,
and that it should not be treated as a server error. Its subclasses are `BpmnProcessDefinitionNotFoundException` and
`BpmnTaskFormNotFoundException`. Finding A4 of [PZ-13547](https://dimpact.atlassian.net/browse/PZ-13547) adds checks
before a zaak is created in Open Zaak: the bound CMMN case definition must be deployed, the zaaktype must have the
statustype "Intake", and the bound BPMN process definition must have an active version. Read literally, the spec
makes such a gap a 500 at `SEVERE`, while the existing BPMN check answers 409 at `WARNING`. Which status and log level
does ZAC give to a gap in the functional setup of a zaaktype?

## Decision Drivers

* The specs hold no two rules that require a different status or log level for the same request
* A functioneel beheerder can fix the gap, and the response names it with an error code
* Operators can tell a gap in the functional setup of a zaaktype from a failure of ZAC or its deployment
* The same gap is answered the same way for CMMN and BPMN zaaktypes
* The rule covers no more than the change implements, so no existing path breaks it
* Storing a configuration stays input validation, answered with 400 at `Level.FINE`

## Considered Options

* A narrow rule: a gap that a setup check finds before ZAC creates a zaak or starts its process is answered with 409
* A broad rule: every gap in the functional setup of a zaaktype is answered with 409
* Every setup gap is answered with 500, as the spec reads now

## Decision Outcome

Chosen option: "A narrow rule: a gap that a setup check finds before ZAC creates a zaak or starts its process is
answered with 409", because it is the only option that removes the conflict between the spec and `ZacSetupException`
without requiring the reclassification of failures outside PZ-13547.

When ZAC checks the functional setup of a zaaktype before it creates a zaak or starts its process, and the check finds
a gap that a functioneel beheerder fixes, ZAC throws a subclass of `ZacSetupException` with an error code that names
the gap. `RestExceptionMapper` answers it with HTTP 409 and logs it at `Level.WARNING`, without its stack trace. The
rule has three limits:

* Storing a configuration is input validation, answered with HTTP 400 and logged at `Level.FINE`. A new or changed
  binding to a definition that is not deployed is refused for both engines. A CMMN binding is also refused when it
  did not change and its case definition is gone, because reading and storing the configuration needs that case
  definition for its plan items. An unchanged BPMN binding is not looked up again.
* Other failures caused by the setup of a zaaktype keep the status and log level they have. A missing eindstatus when
  a zaak is closed stays a `StatusTypeNotFoundException`, answered with HTTP 500 at `Level.SEVERE`, and the existing
  `ZacSetupException` subclasses keep their 409.
* A technical or deployment configuration gap, such as SmartDocuments or BRP protocollering, and a zaaktype without a
  configuration or process binding, stay HTTP 500 at `Level.SEVERE`.

The OpenSpec change `fix-zaaktype-configuration-and-zaak-findings` records the rule in the spec
`configuration-error-classification`, as a new requirement and a modified "Misconfiguration-only exceptions are
classified as server errors".

### Consequences

* Good, because the spec describes the behaviour that `ZacSetupException` already has.
* Good, because a CMMN and a BPMN zaaktype whose process cannot start get the same status and log level.
* Good, because the frontend shows the translated message of a 409 in its detailed error dialog, and the log records
  of a 4xx carry no stack trace.
* Bad, because two setup gaps can still get a different status, for example the missing statustype "Intake" (409) and
  a missing eindstatus (500). Reclassifying the other failures needs a decision of its own.
* Bad, because a new setup check has to choose a `ZacSetupException` subclass, or it ends up as a 500.

### Confirmation

Not checked automatically. `RestExceptionMapperTest` asserts the status and the log level of each case of the rule:
the setup checks give 409 at `WARNING`, storing a configuration with a case definition that is gone gives 400 at
`FINE`, a `StatusTypeNotFoundException` and a missing configuration give 500 at `SEVERE`.

## Pros and Cons of the Options

### A narrow rule: a gap that a setup check finds before ZAC creates a zaak or starts its process is answered with 409

* Good, because it meets all decision drivers.
* Bad, because the line between a setup check and another setup failure must be explained, in this ADR and in the
  spec.

### A broad rule: every gap in the functional setup of a zaaktype is answered with 409

* Good, because all setup gaps of a zaaktype get the same answer.
* Bad, because existing paths, such as the missing eindstatus, break the rule until each of them is reclassified,
  which is outside PZ-13547.
* Bad, because it also covers storing a configuration, which must stay a 400.

### Every setup gap is answered with 500, as the spec reads now

* Good, because the spec does not change.
* Bad, because `BpmnProcessDefinitionNotFoundException` would have to change from 409 to 500, or would answer
  differently from the same gap for CMMN.
* Bad, because operators would see a gap that a functioneel beheerder fixes in the catalogue as a failure of ZAC.

## More Information

* [PZ-13547](https://dimpact.atlassian.net/browse/PZ-13547)
* The OpenSpec change `fix-zaaktype-configuration-and-zaak-findings`, design decisions D5 and D10.
* The spec `configuration-error-classification`.
* [ADR 0021](0021-log-only-typed-log-events-through-zaclogger.md) for the typed log event that `RestExceptionMapper`
  writes.
