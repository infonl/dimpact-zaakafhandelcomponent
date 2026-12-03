## Context

See `proposal.md` for the three places and why they matter. The current state that shapes the approach:

- `ZaaktypeConfigurationNotFoundException` extends `ServerErrorException`, which `RestExceptionMapper` answers with 500
  at `SEVERE`, and with the exception message in the `exception` field of the body. It is thrown by
  `ZaaktypeConfigurationService.readConfiguration`, by `ZaakRestService.assertCanAddBetrokkene` and
  `ZaakRestService.startZaak`, by `ZaakProcessService.readProcessBinding` (a configuration without a process
  binding) and by `SmartDocumentsTemplatesService.storeTemplatesMapping`.
- `ZacSetupException(message, errorCode)` is answered with 409 at `WARNING`, with its error code and its message.
  `BpmnProcessDefinitionNotFoundException` and `BpmnTaskFormNotFoundException` extend it.
- `configuration-error-classification` says that a failure no caller input can cause is a 500 at `SEVERE`, and that
  a lookup by a caller-supplied value answers 404. Both 409s of `ZacSetupException` conflict with the first rule.
- Since PZ-13662, `createZaak` refuses a zaaktype without a configuration with a 400 before it calls
  `assertCanAddBetrokkene` or `startZaak`, so those two throws no longer fire when a zaak is created.
- In `PlanItemsRestService.doUserEventListenerPlanItem` with `INTAKE_AFRONDEN`, `handleIntakeAfronden` first sets the
  case variable `ontvankelijk` and only then reads the configuration for a niet-ontvankelijk intake. The user event
  listener is started after `handleIntakeAfronden` returns.
- Both exception classes are `RuntimeException`s. `ProductaanvraagService` catches `RuntimeException`, so a
  productaanvraag is handled the same whichever base class the exception has.

## Goals / Non-Goals

**Goals:**
- One rule in ZAC for a setup gap, recorded in an ADR, that the existing BPMN 409s already follow.
- No 500 for a missing zaaktype configuration at the three places, and no partial change at place 3.

**Non-Goals:**
- Moving other setup failures, such as `StatusTypeNotFoundException` when a zaak is closed or `ZaakProcessService`
  failing to start a case, to the new rule. They keep their status until a change of their own.
- A niet-ontvankelijk intake of a zaaktype whose configuration has no niet-ontvankelijk resultaattype: today the
  zaak is then not closed, silently. That is a gap of its own; a configuration that `isValidForZaakCreation` has one
  for CMMN.
- Changing the message in the `exception` field of a 409. The messages name only zaaktype UUIDs.

## Decisions

### D1. The rule: a setup gap that a functioneel beheerder can fix is a 409 at `WARNING`

ZAC classifies a failure by who can fix it:

| Who can fix it | Example | Answer |
|---|---|---|
| The caller | A zaaktype UUID in the path that ZAC does not know | 4xx at `FINE` (404 for a lookup by a caller-supplied value, 400 for invalid input) |
| A functioneel beheerder, in ZAC | A missing zaaktype configuration, a BPMN process definition or task form that cannot be found | 409 at `WARNING`, `ZacSetupException` with an error code |
| An operator, in the deployment or an integration | SmartDocuments switched off, an invalid BRP protocollering configuration | 500 at `SEVERE` |

409 fits because the request is valid but conflicts with the current state of the setup, and it can succeed once the
setup is fixed. `WARNING` makes the gap visible in the logs without paging anyone for a bug that is not there. The
requirement "Misconfiguration-only exceptions are classified as server errors" is narrowed to deployment and
integration configuration, and a new requirement holds the 409.

A new ADR, `0028-answer-a-gap-in-the-functional-setup-of-a-zaaktype-with-409.md`, status `accepted`, records the rule
in the implementation pull request. Confirmation: `RestExceptionMapperTest` covers the mapping of
`ZacSetupException`; the classification of a new exception is not checked automatically.

Alternatives:
- 500 at `SEVERE` for every setup gap, and turn the BPMN 409s into 500s. It matches the current spec text, but it
  reports a gap that a beheerder can fix as a bug in ZAC, and it is what the ticket asks to remove.
- 400 at `FINE`, like the 400 of PZ-13662 for a zaaktype that is not offered. That 400 fits zaak creation, where the
  caller chooses the zaaktype. On an existing zaak the caller chose nothing wrong, and `FINE` hides the gap from the
  logs that a beheerder or operator reads.

### D2. `ZaaktypeConfigurationNotFoundException` becomes a `ZacSetupException`

`ZaaktypeConfigurationNotFoundException(message)` extends `ZacSetupException(message,
ERROR_CODE_ZAAKTYPE_OF_ZAAK_NOT_SET_UP)` instead of `ServerErrorException`. Every place that throws it looks up the
configuration of the zaaktype of a zaak that exists or is being started, so place 2 and place 3 answer 409 without a
change at the throw site, and `ZaakProcessService.readProcessBinding` follows the same rule.

The new error code is `msg.error.zaaktype.of.zaak.not.set.up`, with the texts:
- nl: "Het zaaktype van deze zaak is niet volledig ingericht. Neem contact op met de functioneel beheerder."
- en: "The zaaktype of this zaak is not fully set up. Please contact the functional administrator."

The existing `msg.error.zaaktype.configuration.not.found` ("Zaaktypeconfiguratie niet gevonden.") stays for the 404
of D3, where the reader is a beheerder.

Alternative: throw a new exception at places 2 and 3 only and leave the class a 500 elsewhere. That keeps two
answers for the same gap, against D1.

### D3. Place 1: a new exception for a configuration that the request names, answered 404

`SmartDocumentsTemplatesService.storeTemplatesMapping` throws a new
`RequestedZaaktypeConfigurationNotFoundException(zaaktypeUuid)` when `findConfiguration` returns `null`. It is a
`RuntimeException`, not a `WebApplicationException`; `RestExceptionMapper` answers it in a branch of its own with
404, `ERROR_CODE_ZAAKTYPE_CONFIGURATION_NOT_FOUND` and `Level.FINE`. The lookup already comes before
`deleteTemplateMapping`, so nothing is deleted or stored. `zaaktypeConfigurationChanged` is not reached.

Alternatives:
- A `jakarta.ws.rs.NotFoundException`, like `ReferenceTableNotFoundException`. The mapper then puts the exception
  message in the `message` field instead of an error code, so the frontend cannot translate it.
- Check the configuration in `ZaaktypeConfigurationRestService` before calling the service. The service is the one
  that needs the configuration, and other callers would still get the exception of D2.

### D4. Place 3: read the configuration before the case variable is set

`handleIntakeAfronden` reads the configuration, with `readConfiguration`, before it calls
`zaakVariabelenService.setOntvankelijk`, and only when the intake is closed as niet-ontvankelijk. The rest of the
handling does not change. So a refused request sets no case variable, closes no zaak and starts no user event
listener. An intake closed as ontvankelijk does not need the configuration and is handled as before. The policy
checks stay first, so a user without rights keeps getting a 403.

### D5. Place 2 needs no change in `ZaakRestService`

`updateZaak` calls `assertCanAddBetrokkene` after `checkZaakUpdatePermissions` and before it changes anything, and
`assertCanAddBetrokkene` already throws `ZaaktypeConfigurationNotFoundException`. With D2 the update answers 409, and
a user without rights keeps getting a 403.

### D6. Tests

- Unit: `RestExceptionMapperTest` (409 at `WARNING` with the new code for `ZaaktypeConfigurationNotFoundException`,
  404 at `FINE` for the new exception), `SmartDocumentsTemplatesServiceTest` (the new exception, nothing deleted or
  stored), `PlanItemsRestServiceTest` (niet-ontvankelijk without configuration: no case variable, no close, no user
  event listener; ontvankelijk without configuration: handled as before), `ZaakRestServiceTest` (update of a zaak
  whose zaaktype has no configuration throws before any change), and the existing tests that expect
  `ZaaktypeConfigurationNotFoundException`.
- Itest `ZaaktypeCmmnConfigurationRestServiceSmartDocumentsTest`, which already covers the SmartDocuments mapping:
  storing mappings for a random zaaktype UUID answers 404 with the exact body, and the mappings of a configured
  zaaktype are unchanged.
- Places 2 and 3 get no itest: a zaak whose zaaktype has no configuration cannot be created through ZAC, so the
  itest would have to create it in Open Zaak directly and keep it out of the other itests that list zaken.

### D7. Logging follows the rules that PR #8084 enforces

The change adds no log statement. `RestExceptionMapper` logs each failure once, a 409 and a 404 without the
exception, only with its class name, as for every 4xx. The exception messages name only zaaktype UUIDs.

### D8. One implementation pull request

The rule, the ADR and the three places go in one pull request, `Solves PZ-13664`, on a branch
`feature/PZ-13664-...`. This planning change can be merged first in a pull request of its own.

## Risks / Trade-offs

- [A client treats any 409 as a concurrent change and asks the user to reload, as PZ-13660 does for the
  configuration screen] → The 409 carries its own error code, and the frontend shows the text of the code. The
  reload text of PZ-13660 belongs to `msg.error.concurrent.update` only.
- [Monitoring that alerts on `SEVERE` stops seeing a missing configuration] → It is logged at `WARNING`, with the
  error code, which a log query can select. The ADR names this consequence.
- [Another caller of `readConfiguration` that the ticket does not name now answers 409 instead of 500] → The only
  other caller, `ZaaktypeRestService.readZaaktype`, reads the configuration only of a zaaktype that is set up for
  zaak creation, so it cannot fail there.

## Migration Plan

No data migration. Deploying the change only alters status codes and log levels. Rollback is a redeploy of the
previous version.
