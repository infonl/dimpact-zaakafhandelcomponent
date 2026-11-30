## Context

See `proposal.md` for the six findings. The relevant state of `main`:

- **Plan items (A5).** `PlanItemsRestService` has three `GET` endpoints without `assertPolicy`:
  `zaak/{uuid}/humanTaskPlanItems`, `zaak/{uuid}/userEventListenerPlanItems` and `humanTaskPlanItem/{id}`. The two
  lists already read the zaak from Open Zaak to convert the plan items. The single plan item reads the zaak UUID from
  its Flowable variables. The two `POST` endpoints check `canStartenTaak`, `canBrondatumZetten` or
  `canVersturenEmail`. The zaak screen loads both lists for every zaak it shows, and the single plan item when a user
  opens a task to start it.
- **Exception mapping (A3).** `RestExceptionMapper` maps known exception types to a status and an `ErrorCode`.
  Anything else falls back to a 500, with `exception.message` in the `exception` field of the response. No entity has
  a `@Version`. When two requests merge the same `ZaaktypeConfiguration`, Hibernate meets an unexpected row count on
  a child collection at flush and throws an `OptimisticLockException`. The flush runs at the commit of
  `ZaaktypeConfigurationBeheerService.storeConfiguration` (`@Transactional(REQUIRED)`), so the `@Transactional`
  interceptor probably wraps the exception before it reaches the mapper.
- **Binding check (A1).** `ZaaktypeConfigurationBeheerService.checkProcessBindingAndReadChangeability` refuses a
  changed binding when the zaaktype version has zaken, and refuses a BPMN key without an active version with
  `ERROR_CODE_BPMN_PROCESS_DEFINITION_NOT_FOUND`. It does not look up CMMN keys. An unknown CMMN key then fails in
  `RestZaaktypeConfigurationConverter.applyProcessDefinition`, through `CmmnService.readCaseDefinition`, with a
  `CaseDefinitionNotFoundException`, a plain `RuntimeException` that becomes a 500. This happens before the store,
  so nothing is persisted.
- **Key validation (A2).** `RestProcessDefinition.key` is only `@NotBlank`. SmallRye OpenAPI copies Bean Validation
  annotations into the generated schema: `@NotBlank` already shows as the pattern `\S` on `key`. The main spec
  `zaaktype-configuration` requires in "The configuration REST contract stays unchanged" that the generated OpenAPI
  specification of the configuration does not change, apart from a fixed list of exceptions.
- **Zaak creation (A4).** `ZaakRestService.createZaak` creates the zaak in Open Zaak, adds the initiator, assigns the
  zaak, and only then calls `startZaak`. `startZaak` looks up the configuration and its binding, and then starts the
  process. For CMMN, the generic case model has an `UpdateZaakLifecycleListener` on its Intake stage that sets the
  status "Intake". `ZgwApiService.createStatusForZaak` throws `StatusTypeNotFoundException` when the zaaktype has no
  such statustype, and the request fails after the zaak exists. `CmmnService.startCase` catches a missing case
  definition and only logs it, so that zaak gets no case at all. `BpmnService.startProcess` throws
  `BpmnProcessDefinitionNotFoundException`, a `ZacSetupException`, after the zaak exists. The zaaktype list of the
  create-zaak screen already hides zaaktypes that fail `ProcessBinding.isZaaktypeReady`, the full inrichtingscheck,
  so the findings only happen through the API or after the setup changed.
- **Edit screen (U3).** `parameters-edit.component.ts` disables Opslaan through `canSave`, which includes
  `!updateZaakafhandelparametersMutation.isPending()`. `opslaan()` calls `mutate` without a guard of its own. TanStack
  Query sets `isPending` through its notify scheduler, so the signal, and the disabled state of the button, change
  only after the click handler has returned.
- **Logging.** ADR 0021 and `docs/development/logging.md` require that backend code logs only typed `LogEvent`s
  through `ZacLogger`. PR #8084 (stack 5 of PZ-13482, not merged yet) enforces this: an ArchUnit rule in
  `ArchitectureTest` and the Detekt rules `ForbiddenImport/logging` and `ForbiddenMethodCall/logging` fail the
  build when production code uses `java.util.logging.Logger`, `System.Logger`, SLF4J, JBoss Logging, Log4j, Commons
  Logging or kotlin-logging, writes to `System.out` or `System.err`, or calls `printStackTrace()`. On `main`, no
  backend class that this change touches uses another logging API: the classes that log, among them
  `RestExceptionMapper`, `CmmnService` and `BpmnProcessBinding`, log through `ZacLogger`, and PR #8083 (stack 4,
  merged) converted `PlanItemsRestService` and `ZaaktypeConfigurationBeheerService`, the two that still used
  `java.util.logging.Logger`. The other classes, such as `ZaakRestService`, do not log. `RestExceptionMapper` logs
  every mapped exception as `ExceptionMappedToResponse` with `httpStatus`, `errorCode` and, for a 4xx, `errorType`
  without the exception.

## Goals / Non-Goals

**Goals:**
- Each finding gets the status and error code that the specs describe, with a unit test, and an integration test
  where the itest setup allows one.
- Each fix stays inside the code path of its finding. Only the A3 mapping and the A4 pre-check touch shared code.
- Small pull requests that can be reviewed and merged one at a time, A5 first.
- All new and changed backend code follows the logging rules that PR #8084 enforces (D9), so each pull request
  passes `ArchitectureTest` and Detekt also after #8084 is merged.

**Non-Goals:**
- A version column for optimistic locking on `ZaaktypeConfiguration`. That needs a migration, a field in the REST
  payload and frontend work, and it changes how stale saves behave. It deserves its own story.
- Removing `exception.message` from 500 responses in general. The frontend shows that field for 5xx errors, so
  changing it touches every error dialog.
- Running the A4 checks before a zaak is created from a productaanvraag. That path logs a failure and leaves the
  productaanvraag unclaimed. Refusing it earlier changes how productaanvragen are retried, which is a functional
  decision.
- Deriving the statustypes a CMMN model needs from its lifecycle listeners. ZAC treats "Intake" as required for
  CMMN in the inrichtingscheck already.
- Editing a configuration that is bound to a CMMN case definition that is no longer deployed. Reading and storing it
  needs the case definition for its plan items; this change only turns the 500 of a save into a clear 400 (D3).
- Reclassifying other failures caused by the setup of a zaaktype, such as the 500 of `StatusTypeNotFoundException`
  for a missing eindstatus when a zaak is closed. They keep their current status (D10).
- Changing the status for a zaaktype without a configuration or without a process binding. It stays a 500 (D5);
  this change only makes sure that no zaak is created first.

## Decisions

### D1. A5: `canLezen` on the zaak for all three plan item reads

The two lists call `assertPolicy(policyService.readZaakRechten(zaak, loggedInUser).canLezen)` right after they read
the zaak, before the plan items are listed from Flowable. `readHumanTaskPlanItem` reads the zaak UUID from the plan
item, reads the zaak, and makes the same check before it converts the plan item.

`canLezen`, not `canStartenTaak`: the lists only show what can be started, and starting still requires
`canStartenTaak` in `doHumanTaskPlanItem`. A raadpleger who opens a zaak must keep getting its menu without a 403
dialog. `readHumanTaskPlanItem` is added to the scope although the ticket does not name it. It has the same gap, and
the fix is one line in the same class.

Alternative: a check on the CDI method or a JAX-RS filter. ZAC checks rights in the REST service with
`assertPolicy`, so this follows the rest of the class.

### D2. A3: map an `OptimisticLockException` anywhere in the cause chain to 409

`RestExceptionMapper.toResponse` gets a branch, before the fallback, that walks `exception` and its causes, so that
a wrapped `OptimisticLockException` is found too. The branch answers `Response.Status.CONFLICT` with a new
`ERROR_CODE_CONCURRENT_UPDATE("msg.error.concurrent.update")` at `Level.FINE`. `logMappedException` already logs a
4xx without its stack trace.

The first implementation task reproduces the conflict, with parallel PUTs on the local stack, and records the actual
exception chain in the pull request. If the chain holds `org.hibernate.StaleStateException` instead of the Jakarta
exception, the branch matches both.

The mapping is global, not specific to the configuration endpoint: an optimistic-lock failure always means that a
concurrent change won, and the losing transaction has rolled back.

Alternative: catch the exception in `ZaaktypeConfigurationRestService` and retry. A retry would silently overwrite
the other beheerder's change, the "last write wins" the ticket wants to make visible.

### D3. A1: look up the CMMN key in `checkProcessBindingAndReadChangeability`

Next to the BPMN lookup, a CMMN key is looked up with a new `CmmnService.findCaseDefinition(key): CaseDefinition?`.
When no case definition is found, the check throws `InputValidationFailedException` with a new
`ERROR_CODE_CMMN_CASE_DEFINITION_NOT_FOUND("msg.error.cmmn.case.definition.not.found")`. `readCaseDefinition` is
rewritten on top of `findCaseDefinition`, which also removes the stray `%` from its message.

The CMMN check runs before the early return for an unchanged binding, unlike the BPMN check. Whenever a CMMN
configuration has a CMMN extension, the converter resolves its bound case definition again in
`RestZaaktypeConfigurationConverter.applyProcessDefinition`, and the conversion of the response does the same. Both
use the throwing `readCaseDefinition`. So for a CMMN binding whose case definition is gone, the early return would
not let the save through: the save would still fail with a 500 a few lines later. Checking first turns that 500
into a clear 400 with the error code. The BPMN check keeps its place, because the BPMN conversion does not need the
process definition to exist (`readBpmnProcessDefinitionName` returns null).

Making such a configuration readable and storable again, without the case definition and without losing its plan
item settings, is a non-goal.

### D4. A2: refuse a control character in the key before any lookup

`ZaaktypeConfigurationBeheerService.checkProcessBindingAndReadChangeability` starts with a check: when the key holds a
character of `\p{Cntrl}` (`U+0000` to `U+001F` and `U+007F`), it throws `InputValidationFailedException` with the
existing `ERROR_CODE_VALIDATION_GENERIC`. The REST service calls this check before the converter and the store, and
the check itself runs before the lookups of D3 and of the BPMN key. So no Flowable query sees the key, and the
response is a 400 with `msg.error.validation.generic`. This follows ADR 0003: the admin screen only offers keys from
the list of deployed definitions, so the check only guards against a hand-made request.

Alternatives:
- A Bean Validation `@Pattern` on `RestProcessDefinition.key`. SmallRye would copy the pattern into the generated
  OpenAPI schema, which the requirement "The configuration REST contract stays unchanged" of `zaaktype-configuration`
  forbids. Allowing it would need a MODIFIED copy of that requirement, whose text is already longer than strict
  validation accepts.
- The stricter XML NCName pattern that Flowable ids follow. It would reject nothing that a deployed definition can
  have, but nothing proves that every key stored so far follows it. Control characters are what the finding is
  about, and they can never be part of a valid key.

### D5. A4: check that the engine can start the zaak before anything is created in Open Zaak

- `ProcessBinding` gets `checkCanStart(zaaktype: ZaakType, definitionKey: String)`, which throws when its engine
  cannot start a process for a zaak of that zaaktype:
  - `CmmnProcessBinding`: throws a new `CmmnCaseDefinitionNotFoundException` when `findCaseDefinition(definitionKey)`
    is null. Throws a new `StatustypeIntakeNotFoundException` when `ztcClientService.readStatustypen(zaaktype.url)`
    has no `isIntake()` statustype. That list is cached.
  - `BpmnProcessBinding`: calls `bpmnService.readProcessDefinitionByProcessDefinitionKey(definitionKey)`, which
    already throws `BpmnProcessDefinitionNotFoundException`.
- `ZaakProcessService.checkCanStart(zaaktypeConfiguration, zaaktype)` reads the binding, which throws the existing
  `ZaaktypeConfigurationNotFoundException` when there is none, and delegates to the binding of its engine.
- `ZaakRestService.createZaak` reads the configuration and calls `checkCanStart` after the policy and input checks,
  and before `zgwApiService.createZaak`. `startZaak` reuses that configuration instead of reading it again.

Both new exceptions extend `ZacSetupException`, so `RestExceptionMapper` already answers 409 and logs at
`Level.WARNING`. This follows `BpmnProcessDefinitionNotFoundException`, whose exception type says that a functional
beheerder must fix the setup and that it is not a server error; D10 records this in the specs. The new error codes are
`ERROR_CODE_ZAAKTYPE_HAS_NO_STATUSTYPE_INTAKE("msg.error.zaaktype.has.no.statustype.intake")` and, for the CMMN case
definition, the code of D3.

A zaaktype without a configuration, or with a configuration without a process binding, keeps its current answer: the
existing `ZaaktypeConfigurationNotFoundException`, a `ServerErrorException`, so a 500 at `Level.SEVERE` with
`msg.error.zaaktype.configuration.not.found`. D5 only moves that check before the zaak is created. The ticket does
not ask for another status, and the create-zaak screen never offers such a zaaktype. So of the A4 checks, only the
engine checks answer 409.

Alternatives:
- Call the full `isZaaktypeReady` before creating the zaak. It checks resultaattypes, roltypes, BRP settings and
  more, with several Open Zaak calls, and would refuse zaken that start fine today.
- Delete the zaak in Open Zaak when starting fails. By then notifications for the zaak, its rollen and its status
  have been sent and indexed, and the delete can fail too. Checking first avoids the half-created state for the
  causes we know of.

### D6. U3: a synchronous guard in `opslaan()`

The component gets a signal `isSaving`. `opslaan()` returns at once when `canSave()` is false, then sets `isSaving`
to true before it calls `mutate`. The `onSettled` callback of `mutate` sets it back to false. `canSave` includes
`!isSaving()`. Because a signal write is synchronous, a second click that arrives before the change detection sees
`canSave()` as false, even while the button is still enabled.

Alternative: `mutateAsync` with a flag around the promise, or a `debounceTime` on the button. A debounce delays every
save and still lets a slow second click through.

### D7. Error codes and texts

| `ErrorCode` | Key | nl |
|---|---|---|
| `ERROR_CODE_CONCURRENT_UPDATE` | `msg.error.concurrent.update` | Iemand anders heeft deze gegevens tegelijk gewijzigd. Uw wijzigingen zijn niet opgeslagen. Herlaad de pagina en probeer het opnieuw. |
| `ERROR_CODE_CMMN_CASE_DEFINITION_NOT_FOUND` | `msg.error.cmmn.case.definition.not.found` | CMMN-model kan niet gevonden worden. |
| `ERROR_CODE_ZAAKTYPE_HAS_NO_STATUSTYPE_INTAKE` | `msg.error.zaaktype.has.no.statustype.intake` | Er kan geen zaak van dit zaaktype worden aangemaakt, omdat het zaaktype geen statustype "Intake" heeft. Neem contact op met de functioneel beheerder. |

The English texts follow the Dutch ones. `backend-constant-translations.spec.ts` checks that every `ErrorCode` has a
translation.

### D8. Five implementation pull requests

Each finding is independent, so each group gets its own pull request, in order of severity:

1. A5: plan item rights (backend).
2. A3: 409 on a concurrent change (backend, i18n).
3. A1 and A2: process definition key checks (backend, i18n).
4. A4: checks before a zaak is created (backend, i18n).
5. U3: one save per click (frontend).

A5 can go out as a hotfix on its own. Each pull request refers to its own subtask of PZ-13547.

### D9. Logging follows the rules that PR #8084 enforces

New and changed backend code logs only through `ZacLogger`, with a typed `LogEvent` (ADR 0021,
`docs/development/logging.md`). It never uses `java.util.logging.Logger`, `println` or `printStackTrace()`, which
#8084 makes fail the build. Per finding:

- **No new log statements.** Each failure in this change already gets exactly one record from `RestExceptionMapper`,
  as `ExceptionMappedToResponse`. A second event at the place of the check would break the rule of one record per
  operation. That record is:
  - A5: 403 at `FINE`. The plan item endpoints use the plain `assertPolicy(policy)`, as the other REST services
    do. `assertPolicy(policy, LOG, PolicyDenied(...))` is for code without the REST mapper, such as the BPMN
    delegates.
  - A3: 409 at `FINE` (D2).
  - A1 and A4: 400 at `FINE` and 409 at `WARNING`, both through existing branches of the mapper. A missing
    configuration or binding stays a 500 at `SEVERE` (D5).
  - A2: 400 at `FINE`, through the existing branch for `InputValidationFailedException`.
  - U3: adds no `console.*` call.
- **The record of a 4xx carries no exception.** `logMappedException` writes a 4xx with only its class name as
  `errorType`. Its message is not logged, so the message of a wrapped Hibernate exception, which can hold SQL and
  values, does not reach the log. The A3 unit test checks this with `LogCapture`.
- **Exception messages hold no personal data.** The messages of `InputValidationFailedException`,
  `StatustypeIntakeNotFoundException` and `CmmnCaseDefinitionNotFoundException` name only the zaaktype UUID and the
  definition key. A `ZacSetupException` is answered with its message in the `exception` field of the response, so
  this matters for the response as well as for any log.
- **Files that #8083 converted.** `PlanItemsRestService` and `ZaaktypeConfigurationBeheerService` log through
  `ZacLogger` since #8083 was merged. The pull requests for A5 and A1 keep that logger and add no log line to them.
  Each pull request is rebased on `main` before it is merged, and `ArchitectureTest` and Detekt must pass, also once
  #8084 is in `main`.
- **If an implementation needs an event after all**, for example because review asks for one, it follows
  `logging.md`:
  - reuse an existing event, such as `ZaaktypeEvent` in `nl.info.zac.log`, before adding one;
  - otherwise add one event per file in a `log` package next to the code;
  - name it in the past tense without an `Event` suffix, with a literal description;
  - use the field names of `LogFieldNames` (`zaaktypeUuid`, `caseDefinitionKey`, `processDefinitionKey`,
    `errorCode`) and simple field types only.

### D10. A gap that ZAC reports in the functional setup of a zaaktype is 409; technical configuration gaps stay 500

ADR [0023](../../../docs/solution-architecture/decisions/0023-answer-a-gap-that-zac-reports-in-the-functional-setup-of-a-zaaktype-with-409.md)
records this decision, because it changes how ZAC classifies exceptions, a cross-cutting convention. This section
explains how the change applies it.

The main spec `configuration-error-classification` requires a 500 at `Level.SEVERE` for any exception "that no
caller-supplied input can cause, only an admin or deployment configuration gap". Taken literally, that also covers
the A4 engine checks, and the existing `ZacSetupException` subclasses already contradict it on `main`: a BPMN process
definition that cannot be found is answered with a 409 at `Level.WARNING`. If this change were archived as it is, the
specs would hold two rules that contradict each other.

The delta of `configuration-error-classification` therefore adds a narrow requirement and refers to it from the
existing one:

- **Covered:** a gap in the functional setup of a zaaktype that ZAC reports as such, with a `ZacSetupException`.
  These are the A4 checks before a zaak is created, and the existing cases: a BPMN process definition or task form
  that ZAC needs and cannot find. The answer is a 409 at `Level.WARNING` with an error code that names the gap. A rule
  for only the checks before a zaak is created would leave the 409 of a missing BPMN task form in breach of the 500
  rule, so the spec and the code would still disagree.
- **Not covered: storing a configuration.** That is input validation of the request: A1 and A2 answer 400 at
  `Level.FINE`, also for an unchanged binding to a case definition that is gone. The requirement says so in a
  scenario, so the 400 of `zaaktype-process-binding` and the 409 rule cannot both apply to one request.
- **Not covered: other failures caused by the setup of a zaaktype.** They keep their current status. An example is a
  missing eindstatus when a zaak is closed: `ZgwApiService` throws `StatusTypeNotFoundException`, which the mapper
  answers 500 at `Level.SEVERE`. A scenario records this. Classifying those failures is a non-goal.
- **Unchanged:** a technical or deployment configuration gap, such as SmartDocuments or BRP protocollering, stays a
  500 at `Level.SEVERE`. Every existing scenario of the requirement is kept.

Alternative: a broad rule for every functional setup gap. It would leave existing paths, such as the missing
eindstatus, in breach of the spec until each of them is reclassified, which is outside the six findings.

Alternative: answer the A4 engine checks with a 500 at `Level.SEVERE` as well. The message would still be
translated, but `BpmnProcessDefinitionNotFoundException` would then answer differently from the same gap for CMMN, and
operators would see a beheerder's catalogue gap as a server failure.

## Risks / Trade-offs

- [An API client or a test reads plan items as a user who may not read the zaak] → It now gets a 403. The zaak
  screen only loads plan items for a zaak the user could open. The itests of `PlanItemsRestServiceTest` use a
  behandelaar of the zaaktype.
- [The `OptimisticLockException` is wrapped in a way that the cause walk does not reach] → Task 2.1 reproduces it and
  records the chain first, and a unit test covers the wrapped form.
- [A 409 on another endpoint where an `OptimisticLockException` used to give a 500] → That is the intended behaviour.
  The frontend shows the translated message for a 409 in the detailed error dialog.
- [An existing configuration is bound to a CMMN key that is no longer deployed] → It cannot be read or stored, today
  and after this change (non-goal). D3 turns the 500 of a save into a clear 400. D5 refuses new zaken with a clear
  409 instead of creating a zaak without a case, as `startCase` does now. The beheerder redeploys the case
  definition, or binds a new zaaktype version to another process.
- [Reviewers disagree with the split of D10] → It only puts the existing behaviour of `ZacSetupException` into the
  spec, and it is the one requirement of this change that is not specific to the six findings. If it is rejected, A4
  falls back to a 500 at `SEVERE`, and only the status in the A4 scenarios and in task 4.6 changes.
- [A concurrent change in Open Zaak between the A4 check and the start, such as a removed statustype] → Published
  zaaktypes and their statustypes cannot change in Open Zaak, so the check stays true.
- [A pull request of this change is merged before #8084, or the other way round] → The change adds no log
  statement and no logging API other than `ZacLogger` (D9), so either order merges without a conflict in logging
  code. Each pull request is rebased on `main` before it is merged, and `ArchitectureTest` and Detekt run on the
  result.
- [A double click before Angular has rendered the component] → `canSave` is false until the form is valid and the
  lookups are loaded, so no early click can save.

## Migration Plan

No migration. Each pull request can be deployed and rolled back on its own. None of them changes stored data or the
REST payloads.
