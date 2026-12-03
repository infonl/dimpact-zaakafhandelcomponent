## Why

The regression test of PR #7989 (a process model per zaaktype version) found six problems that already existed on
`main` ([PZ-13547](https://dimpact.atlassian.net/browse/PZ-13547)). Any logged-in user can list the plan items of
any zaak. Wrong input or two saves at the same time give a 500 instead of a clear error, once with SQL text in the
response. A double click on Opslaan stores a zaaktype configuration twice. A zaak whose process cannot start stays
behind in Open Zaak. This change plans the fix of all six. The ticket's line numbers are from the PR branch; the
code on `main` still has each problem.

| Id | Severity | Problem on `main` |
|---|---|---|
| A5 | High (security) | `GET planitems/zaak/{uuid}/humanTaskPlanItems` and `.../userEventListenerPlanItems` check no rights. `GET planitems/humanTaskPlanItem/{id}` checks none either; the ticket does not name it. |
| A3 | Medium | Two `PUT zaakafhandelparameters/{uuid}` requests at the same time give a 500: `RestExceptionMapper` does not map the `OptimisticLockException` of the losing transaction. |
| A1 | Low | A CMMN key that does not exist gives a 500: `checkProcessBindingAndReadChangeability` checks only BPMN keys, and the converter then throws `CaseDefinitionNotFoundException`. |
| U3 | Low | A double click on Opslaan sends two PUT requests: `opslaan()` has no guard of its own, and `isPending()` of the mutation becomes true only after the click handler. |
| A4 | Low | Creating a zaak of a CMMN zaaktype without statustype "Intake" fails after the zaak exists in Open Zaak. Its rollen and its assignment exist there too. |
| A2 | Very low | A control character, such as NUL, in the process definition key reaches the Flowable query. PostgreSQL refuses it, and the 500 response carries the SQL text in its `exception` field. |

## What Changes

- **A5**: the three `GET` endpoints of `PlanItemsRestService` answer 403 to a user who may not read the zaak
  (`canLezen`). Starting a plan item already requires `canStartenTaak` and does not change.
- **A3**: `RestExceptionMapper` answers 409 with a new error code when it finds an `OptimisticLockException` in the
  exception or any of its causes. The frontend tells the beheerder that nothing was stored and to reload the page.
- **A1**: storing a configuration bound to a CMMN case definition that is not deployed is refused with a 400 and a
  new error code, also when the binding is unchanged, where the save now fails with a 500.
- **A2**: a process definition key with a control character is refused with a 400 and `msg.error.validation.generic`
  before any query runs. The check is in code, not a Bean Validation pattern, so the OpenAPI spec does not change.
- **A4**: `ZaakRestService.createZaak` refuses a zaaktype that the create-zaak screen does not offer, with the same
  rule as the screen, before it creates anything in Open Zaak. A zaaktype that is not valid today in the default
  catalogus is a 400 with a new error code. A zaaktype that is not set up is a 409 with another new error code, after
  ADR 0028. That covers a missing configuration or binding (today a 500 after the zaak exists), a CMMN zaaktype
  without the statustype "Intake", a CMMN case definition that is not deployed, and a BPMN process definition without
  an active version. The rule
  itself also checks that the engine can start the process, so the screen stops offering a BPMN or CMMN zaaktype
  whose process cannot start.
- **U3**: the zaaktype configuration edit screen sends one PUT per save, also after a double click.
- New error codes with Dutch and English texts in the frontend.

Out of scope, each a candidate for a follow-up ticket:
- Optimistic locking with a version column, so that the later of two saves made one after the other from stale
  pages is refused. Today the later save silently wins.
- Hiding `exception.message` in all 500 responses. A2 removes only this cause of SQL text in a response.
- The same checks before a zaak is created from a productaanvraag.
- Control characters in other text fields of the configuration.

## Capabilities

### New Capabilities
- `planitems-leesrecht`: a user can list or read the plan items of a zaak only when they may read that zaak.

### Modified Capabilities
- `zaaktype-process-binding`: a binding is refused with a 400 when its definition key holds a control character or
  names a CMMN case definition that is not deployed. A zaaktype is offered for zaak creation only when its process
  can start, and a zaak is created only of a zaaktype that is offered. The scenario for a zaaktype without a
  configuration of "A zaak starts in the engine its zaaktype is bound to" expects the 409 of a zaaktype that is not
  set up instead of the zaaktype-configuration-not-found error.
- `configuration-error-classification`: a conflicting change made at the same time is answered with a 409.
- `zaaktype-configuration`: one click on Opslaan stores the configuration once.

## Impact

- Backend: `PlanItemsRestService`, `RestExceptionMapper`, `ErrorCode`, `ZaaktypeConfigurationBeheerService`,
  `CmmnService`, `ZaakRestService`, `ZaaktypeRestService`, `ZaakProcessService`, `ProcessBinding`,
  `CmmnProcessBinding`, `BpmnProcessBinding`, and a new `ZaaktypeCreationService`.
- Frontend: `parameters-edit.component.ts`, and new keys in `src/main/app/src/assets/i18n/nl.json` and `en.json`.
- REST: same paths and payloads. The plan item `GET` endpoints can answer 403. `PUT zaakafhandelparameters/{uuid}`
  can answer 400 and 409 where it answered 500. `POST zaken/zaak` answers 400 for a zaaktype that is not valid
  today in the default catalogus, and 409 for one that is not set up, before anything is created, where it failed
  after the zaak existed. `GET zaaktypen` and
  `GET zaaktypen/{uuid}` no longer offer a zaaktype whose process cannot start. The OpenAPI spec does not change.
  The scripts in `scripts/test-data/` already send valid keys and use zaaktypes that are set up completely; they are
  run once to confirm.
- Unit tests and integration tests per finding; see `tasks.md`.
- No database migration and no new ADR: the 409 for a zaaktype that is not set up follows ADR 0028, which already
  classifies a setup gap. The changes follow ADR 0003 (validate in the backend where it adds value against attacks) and
  ADR 0021. They also follow the logging rules that PR #8084 enforces with ArchUnit and Detekt: logging only through
  `ZacLogger` with typed `LogEvent`s, and no exception message with personal data. `RestExceptionMapper` already logs
  each new failure once, so the change adds no log statements. No class it touches uses another logging API than
  `ZacLogger` since PR #8083 was merged.
- Delivered in five implementation pull requests, A5 first; see `tasks.md`. A sixth subtask,
  [PZ-13664](https://dimpact.atlassian.net/browse/PZ-13664), removes the 500 of a missing zaaktype configuration
  outside zaak creation, with an OpenSpec change of its own (design D8).
