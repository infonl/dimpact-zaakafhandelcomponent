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
  `BpmnProcessDefinitionNotFoundException`, a `ZacSetupException`, after the zaak exists.
- **Offered for zaak creation (A4).** `ZaaktypeRestService` offers a zaaktype for zaak creation, in the list
  `GET zaaktypen` and in `GET zaaktypen/{uuid}` (a 404 otherwise), only when `isOfferedForZaakCreation` holds: the
  zaaktype is not a concept and is currently valid, the user has a start role for it, its configuration is
  `isValidForZaakCreation` (a groep, a process binding, and for CMMN a niet-ontvankelijk resultaattype), and
  `ProcessBinding.isZaaktypeReady` holds. For CMMN that is the inrichtingscheck, which checks the statustype "Intake"
  but not whether the bound case definition is deployed. For BPMN it is always true. `createZaak` does not apply this
  rule; it only checks the start right with OPA. So a CMMN zaaktype without "Intake" can only be used through the
  API, while a BPMN zaaktype whose process definition has no active version is also offered on the screen.
- **Edit screen (U3).** `parameters-edit.component.ts` disables Opslaan through `canSave`, which includes
  `!updateZaakafhandelparametersMutation.isPending()`. `opslaan()` calls `mutate` without a guard of its own. TanStack
  Query sets `isPending` through its notify scheduler, so the signal, and the disabled state of the button, change
  only after the click handler has returned.
- **Logging.** ADR 0021 and `docs/development/logging.md` require that backend code logs only typed `LogEvent`s
  through `ZacLogger`. PR #8084 (stack 5 of PZ-13482, merged) enforces this: an ArchUnit rule in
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
- Each fix stays inside the code path of its finding. Only the A3 mapping and the A4 rule for zaak creation touch
  shared code.
- The backend refuses to create a zaak of a zaaktype that the create-zaak screen does not offer, with one rule for
  both.
- Small pull requests that can be reviewed and merged one at a time, A5 first.
- All new and changed backend code follows the logging rules that PR #8084 enforces (D9), so each pull request
  passes `ArchitectureTest` and Detekt.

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
  for a missing eindstatus when a zaak is closed. They keep their current status.
- Resolving the existing conflict between the requirement "Misconfiguration-only exceptions are classified as server
  errors" of `configuration-error-classification` (500 at `SEVERE`) and the 409 at `WARNING` that `ZacSetupException`
  gives on `main` for a BPMN process definition or task form that cannot be found. This change adds no such 409. It
  is a candidate for a follow-up story.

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

### D5. A4: refuse a zaaktype that is not offered for zaak creation, before anything is created in Open Zaak

`createZaak` applies the rule that the create-zaak screen already uses, so the backend refuses what the screen does
not offer:

- The zaaktype part of `ZaaktypeRestService.isOfferedForZaakCreation` moves to a new `@ApplicationScoped` service in
  `nl.info.zac.zaak`, `ZaaktypeCreationService`. Since `filter-zaaktypes-in-catalogi-api` (#8190) the ZTC, not ZAC,
  decides on publicatiestatus and geldigheid: the list and `GET zaaktypen/{uuid}` read
  `ztcClientService.listZaaktypen(defaultCatalogus, ZacTime.today())`, which holds only the definitieve zaaktypes of
  the default catalogus that are valid today. `isSetUpForZaakCreation(zaaktype)` holds the rest of the rule, from
  cheap to expensive as now: a configuration that `isValidForZaakCreation`, and `ZaakProcessService.isZaaktypeReady`.
  `ZaaktypeRestService` keeps the user part (`mayStartZaakOfZaaktype`) and calls `isSetUpForZaakCreation`, so the
  list and `GET zaaktypen/{uuid}` keep their rule. `isOfferedForZaakCreation(zaaktype)` adds that the zaaktype is in
  that same, cached list, before `isSetUpForZaakCreation`; it needs that condition because `createZaak` reads the
  zaaktype of the request by its UUID, which can be any version in any catalogus. The lookup in that list is one
  function of the service, `findZaaktypeInDefaultCatalogus(uuid)`, which both `isOfferedForZaakCreation` and
  `GET zaaktypen/{uuid}` use.
- `ProcessBinding.isZaaktypeReady` gets the definition key of the binding, and both engines check that their process
  can start. `CmmnProcessBinding` also requires the bound case definition to be deployed, with `findCaseDefinition`
  of D3. `BpmnProcessBinding` requires an active version of the bound process definition, with
  `findProcessDefinitionByProcessDefinitionKey`, instead of always answering true. So the screen also stops offering
  a zaaktype whose process cannot start.
- `createZaak` calls `ZaaktypeCreationService.assertOfferedForZaakCreation` right after the existing
  `canStartenZaak` policy check and before `zgwApiService.createZaak`, so the REST service holds no rule of its own.
  After the policy check, so a user without a start right keeps getting a 403. The service refuses the zaaktype in
  two ways, after who can fix it (ADR 0028):
  - When `findZaaktypeInDefaultCatalogus` does not find it, it throws `InputValidationFailedException` with a new
    `ERROR_CODE_ZAAKTYPE_NOT_OFFERED_FOR_ZAAK_CREATION("msg.error.zaaktype.not.offered.for.zaak.creation")`, which
    the mapper answers 400 at `Level.FINE`. The caller chose a zaaktype that is not valid, and fixes it by choosing
    another one.
  - When `isSetUpForZaakCreation` is false, it throws a new `ZaaktypeNotSetUpForZaakCreationException`, a
    `ZacSetupException` with a new
    `ERROR_CODE_ZAAKTYPE_NOT_SET_UP_FOR_ZAAK_CREATION("msg.error.zaaktype.not.set.up.for.zaak.creation")`, which the
    mapper answers 409 at `Level.WARNING`. The request is valid, it conflicts with the setup of the zaaktype, and a
    functioneel beheerder fixes it.
- `createZaak` now calls `assertCanAddBetrokkene` before the policy check, and it throws
  `ZaaktypeConfigurationNotFoundException`, a 409, when the zaaktype has no configuration. So the order becomes: read
  the zaaktype, the `canStartenZaak` policy check, `assertOfferedForZaakCreation`, and then `assertCanAddBetrokkene`,
  which then always finds a configuration. A user without a start right now gets the 403 also when the betrokkenen
  of the request are not allowed, where they got that 400 first.

The 409 covers every setup cause of A4: no configuration or no binding (today a 500 after the zaak exists), no
statustype "Intake", a case definition that is not deployed (today a zaak without a case), a BPMN process definition
without an active version, and another failure of the inrichtingscheck. The 400 covers a zaaktype of another
catalogus, a concept zaaktype and a zaaktype that is not currently valid. The screen offers none of them.

A 400 for the setup causes too was the first version of this design. ADR 0028, accepted while this change was open,
answers a gap that a functioneel beheerder fixes with a 409 at `WARNING`, so a 400 at `FINE` would hide the gap from
the logs and tell the caller that the request is wrong. The catalogus check stays a 400, not a 404 like
`GET zaaktypen/{uuid}`: the zaaktype of the request exists, and a 404 on a `POST` suggests that the endpoint does not
exist. An incomplete zaaktype in Open Zaak, which the inrichtingscheck finds, is fixed in the catalogus and not in
ZAC, but by a functioneel beheerder and not by an operator, so it is a 409 too.

The integration tests create zaken of nine zaaktypes, CMMN test 1 to 4 and BPMN test 1 to 5. All nine are in the list
`GET zaaktypen` of `BEHEERDER_1` in `ZaakRestServiceTest`, which applies `isOfferedForZaakCreation`, and the four CMMN
zaaktypes pass the inrichtingscheck in `HealthCheckRestServiceTest`, so the rule refuses none of their requests.

Alternatives:
- Engine-specific checks with their own 409 and error code (the earlier version of this plan). They name the gap
  exactly, but they add a second rule next to the one of the screen.
- One 400 for every cause. It refuses a setup gap as wrong input of the caller, against ADR 0028.
- Delete the zaak in Open Zaak when starting fails. By then notifications for the zaak, its rollen and its status
  have been sent and indexed, and the delete can fail too. Checking first avoids the half-created state.

### D6. U3: `isPending` before the next click, for every write

`canSave` already checks `!isPending()` of the mutation, but TanStack Query sends the new state of a mutation through
`notifyManager`, which by default waits a `setTimeout`. A second click that arrives before then sees `canSave()` as
true. `createZacQueryClient` sets the scheduler of `notifyManager` to `queueMicrotask`. `mutate` starts the write
synchronously, so `isPending()` is true before the browser handles the next click. This fixes every button, form and
check that reads `isPending` of a mutation, not only Opslaan, and `parameters-edit` needs no guard of its own.

Alternatives:
- A signal `isSaving` in the component, set before `mutate` and reset in `onSettled`. It fixes one screen and every
  other screen needs the same code.
- A wrapper around `injectMutation` that ignores `mutate` while a write is in flight. ADR 0027 removed such wrappers,
  and some screens run one mutation for several rows at once.
- `mutateAsync` with a flag around the promise, or a `debounceTime` on the button. A debounce delays every save and
  still lets a slow second click through.

### D7. Error codes and texts

| `ErrorCode` | Key | nl |
|---|---|---|
| `ERROR_CODE_CONCURRENT_UPDATE` | `msg.error.concurrent.update` | Iemand anders heeft deze gegevens tegelijk gewijzigd. Uw wijzigingen zijn niet opgeslagen. Herlaad de pagina en probeer het opnieuw. |
| `ERROR_CODE_CMMN_CASE_DEFINITION_NOT_FOUND` | `msg.error.cmmn.case.definition.not.found` | CMMN-model kan niet gevonden worden. |
| `ERROR_CODE_ZAAKTYPE_NOT_OFFERED_FOR_ZAAK_CREATION` | `msg.error.zaaktype.not.offered.for.zaak.creation` | Van dit zaaktype kan geen zaak worden aangemaakt, omdat het zaaktype niet geldig is. |
| `ERROR_CODE_ZAAKTYPE_NOT_SET_UP_FOR_ZAAK_CREATION` | `msg.error.zaaktype.not.set.up.for.zaak.creation` | Van dit zaaktype kan geen zaak worden aangemaakt, omdat het zaaktype niet volledig ingericht is. Neem contact op met de functioneel beheerder. |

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

A sixth subtask, [PZ-13664](https://dimpact.atlassian.net/browse/PZ-13664), removes the 500 of
`ZaaktypeConfigurationNotFoundException` outside zaak creation, where this change leaves it:

- `POST zaakafhandelparameters/{uuid}/smartdocuments-templates-mapping`, through
  `SmartDocumentsTemplatesService.storeTemplatesMapping`, for a zaaktype without configuration whose UUID the
  caller supplies;
- `PUT zaken/zaak/{uuid}`, through `ZaakRestService.assertCanAddBetrokkene`, for a zaak whose zaaktype has no
  configuration;
- closing the intake as niet-ontvankelijk in `PlanItemsRestService`, through
  `ZaaktypeConfigurationService.readConfiguration`, for the same zaak.

It gets an OpenSpec change of its own. The choice of status for the last two belongs with the existing conflict
between the 500 rule of `configuration-error-classification` and the 409 of `ZacSetupException` (non-goals), so that
ZAC ends up with one rule.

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
  - A1, A2 and A4: 400 at `FINE`, through the existing branch for `InputValidationFailedException`.
  - U3: adds no `console.*` call.
- **The record of a 4xx carries no exception.** `logMappedException` writes a 4xx with only its class name as
  `errorType`. Its message is not logged, so the message of a wrapped Hibernate exception, which can hold SQL and
  values, does not reach the log. The A3 unit test checks this with `LogCapture`.
- **Exception messages hold no personal data.** The messages of the new `InputValidationFailedException`s name only
  the zaaktype UUID and the definition key.
- **Files that #8083 converted.** `PlanItemsRestService` and `ZaaktypeConfigurationBeheerService` log through
  `ZacLogger` since #8083 was merged. The pull requests for A5 and A1 keep that logger and add no log line to them.
  Each pull request is rebased on `main` before it is merged, and `ArchitectureTest` and Detekt must pass.
- **If an implementation needs an event after all**, for example because review asks for one, it follows
  `logging.md`:
  - reuse an existing event, such as `ZaaktypeEvent` in `nl.info.zac.log`, before adding one;
  - otherwise add one event per file in a `log` package next to the code;
  - name it in the past tense without an `Event` suffix, with a literal description;
  - use the field names of `LogFieldNames` (`zaaktypeUuid`, `caseDefinitionKey`, `processDefinitionKey`,
    `errorCode`) and simple field types only.

## Risks / Trade-offs

- [An API client or a test reads plan items as a user who may not read the zaak] → It now gets a 403. The zaak
  screen only loads plan items for a zaak the user could open. The itests of `PlanItemsRestServiceTest` use a
  behandelaar of the zaaktype.
- [The `OptimisticLockException` is wrapped in a way that the cause walk does not reach] → Task 2.1 reproduces it and
  records the chain first, and a unit test covers the wrapped form.
- [A 409 on another endpoint where an `OptimisticLockException` used to give a 500] → That is the intended behaviour.
  The frontend shows the translated message for a 409 in the detailed error dialog.
- [An existing configuration is bound to a CMMN key that is no longer deployed] → It cannot be read or stored, today
  and after this change (non-goal). D3 turns the 500 of a save into a clear 400. D5 stops offering the zaaktype and
  refuses new zaken with a clear 400, instead of creating a zaak without a case, as `startCase` does now. The
  beheerder redeploys the case definition, or binds a new zaaktype version to another process.
- [An API client creates zaken of a zaaktype that the screen does not offer] → It now gets a 400. The integration
  tests do not (D5), and `scripts/test-data/create-zaak.py` uses zaaktypes that its configure script sets up; task
  4.9 runs it.
- [The screen stops offering a zaaktype that it offers today] → Only a zaaktype whose process cannot start: a BPMN
  zaaktype whose process definition has no active version, or a CMMN zaaktype whose case definition is not deployed.
  Creating a zaak of it fails today, after the zaak exists in Open Zaak.
- [The inrichtingscheck runs on every zaak creation] → It reads the ZTC data that `ZtcClientService` caches, and the
  screen already runs it for every zaaktype each time the list is read.
- [A concurrent change in Open Zaak between the A4 check and the start, such as a removed statustype] → Published
  zaaktypes and their statustypes cannot change in Open Zaak, so the check stays true.
- [A double click before Angular has rendered the component] → `canSave` is false until the form is valid and the
  lookups are loaded, so no early click can save.

## Migration Plan

No migration. Each pull request can be deployed and rolled back on its own. None of them changes stored data or the
REST payloads.
