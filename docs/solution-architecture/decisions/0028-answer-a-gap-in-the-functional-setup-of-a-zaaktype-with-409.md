---
status: accepted
date: 2026-12-02
decision-makers: Team Genève
tags: [backend, rest, error-handling, logging]
---

# Answer a gap in the functional setup of a zaaktype with 409

## Context and Problem Statement

ZAC had two rules for a request that fails because a zaaktype is not set up completely. The spec
`configuration-error-classification` answered every failure that no caller input can cause with a 500, logged at
`SEVERE`. `ZacSetupException` answered a BPMN process definition or task form that cannot be found with a 409, logged
at `WARNING`. A missing zaaktype configuration followed the first rule, so a behandelaar who worked on a zaak of such
a zaaktype got the answer for a bug in ZAC, and the operators were alerted for a gap that a functioneel beheerder
fixes. [PZ-13664](https://dimpact.atlassian.net/browse/PZ-13664).

## Decision Drivers

* The status code and the log level tell who can fix the failure: the caller, a functioneel beheerder or an operator.
* A setup gap is visible in the logs, without an alert for a bug that is not there.
* One rule for every setup gap, also for the existing 409s of `ZacSetupException`.

## Considered Options

* 409 at `WARNING` for a gap that a functioneel beheerder can fix in ZAC
* 500 at `SEVERE` for every setup gap
* 400 at `FINE` for every setup gap

## Decision Outcome

Chosen option: "409 at `WARNING` for a gap that a functioneel beheerder can fix in ZAC", because it is the only
option that tells a setup gap apart from both a bug and a wrong request, and the existing BPMN 409s already follow it.

ZAC classifies a failure of a REST request by who can fix it:

| Who can fix it | Example | Answer |
|---|---|---|
| The caller | A zaaktype UUID in the path that ZAC does not know, invalid input | 4xx at `FINE`: 404 for a lookup by a value from the request, 400 for invalid input |
| A functioneel beheerder, in ZAC | A missing zaaktype configuration, a BPMN process definition or task form that cannot be found | 409 at `WARNING`, through a `ZacSetupException` with an error code |
| An operator, in the deployment or an integration | SmartDocuments switched off, an invalid BRP protocollering configuration | 500 at `SEVERE` |

A 409 fits a setup gap: the request is valid, it conflicts with the current setup, and it succeeds once the setup is
fixed.

### Consequences

* Good, because the error code of a 409 tells the user to contact the functioneel beheerder, where a 500 suggests a
  bug in ZAC.
* Good, because the existing 409s of `ZacSetupException` no longer conflict with the spec.
* Bad, because monitoring that alerts on `SEVERE` no longer sees a setup gap. A log query on `WARNING` and the error
  code finds it.
* Bad, because other setup failures, such as the 500 of `StatusTypeNotFoundException` for a missing eindstatus when a
  zaak is closed, still follow the old rule until a change of their own moves them.

### Confirmation

`RestExceptionMapperTest` checks that a `ZacSetupException` is answered with 409 at `WARNING`. Whether a new exception
for a setup gap extends `ZacSetupException` is not checked automatically.

## Pros and Cons of the Options

### 409 at `WARNING` for a gap that a functioneel beheerder can fix in ZAC

* Good, because the status code and the log level name who can fix the failure.
* Bad, because a developer has to decide for each new exception whether a beheerder or an operator can fix it.

### 500 at `SEVERE` for every setup gap

* Good, because it matches the earlier text of `configuration-error-classification`.
* Bad, because it reports a gap that a beheerder can fix as a bug in ZAC, and turns the existing BPMN 409s into 500s.

### 400 at `FINE` for every setup gap

* Good, because it matches the 400 for a zaaktype that is not offered for zaak creation, where the caller chose the
  zaaktype.
* Bad, because on an existing zaak the caller chose nothing wrong, and `FINE` hides the gap from the logs.

## More Information

The OpenSpec change `missing-zaaktype-configuration-status` applies the rule to a missing zaaktype configuration.
