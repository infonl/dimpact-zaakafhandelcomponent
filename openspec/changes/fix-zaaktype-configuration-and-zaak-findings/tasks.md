Each group is one pull request (design D8), branched from `main` and named `feature/PZ-XXX-...` after the subtask of
PZ-13547 in its heading, which its footer solves with `Solves PZ-XXX`. Before each commit, run
`./gradlew spotlessApply detektApply` and fix what `./gradlew detekt` reports (backend), or `npm run lint` in
`src/main/app` (frontend).

New and changed backend code follows the logging rules that PR #8084 enforces (design D9). It logs only typed
`LogEvent`s through `ZacLogger`, and never uses `java.util.logging.Logger` or another logging API, `println`,
`System.out`/`System.err` or `printStackTrace()`. Exception messages hold no personal data. The tasks below add no
log statements, because `RestExceptionMapper` already logs each failure once. The last task of each backend group
checks the rules again after a rebase on `main`.

## 1. A5: plan item rights (pull request 1, PZ-13659)

- [x] 1.1 In `PlanItemsRestService.listHumanTaskPlanItems` and `listUserEventListenerPlanItems`, read the zaak first
      and call `assertPolicy(policyService.readZaakRechten(zaak, loggedInUserInstance.get()).canLezen)` before
      the plan items are listed from Flowable (design D1). Use the plain `assertPolicy` without a `PolicyDenied`
      event, add no log line, and keep the `ZacLogger` that #8083 gave the class (design D9). Verify with
      `./gradlew compileKotlin`.
- [x] 1.2 In `readHumanTaskPlanItem`, read the zaak of the plan item and make the same check before the plan item is
      converted (design D1). Verify with `./gradlew compileKotlin`.
- [x] 1.3 In `PlanItemsRestServiceTest` (unit), test for each of the three endpoints that a user without `canLezen`
      gets a `PolicyException` and that `cmmnService` lists or converts no plan items, and that a user with
      `canLezen` gets the plan items as before. Verify with
      `./gradlew test --tests "nl.info.zac.app.planitems.PlanItemsRestServiceTest"`.
- [x] 1.4 In the itest `PlanItemsRestServiceTest`, call the three endpoints for the zaak of test zaaktype 3 as a user
      without a role for that zaaktype, such as `BEHANDELAAR_2` in `ZaakRestServiceTest` (check that this user has
      none for zaaktype 3), and assert 403 with `msg.error.server.forbidden`. Verify with
      `KIND_PORT_OFFSET=2000 ./gradlew itest --tests "nl.info.zac.itest.PlanItemsRestServiceTest"`.
- [x] 1.5 On the local kind stack, open a zaak as a raadpleger and as a behandelaar, and check that the zaak menu and
      starting a task work as before, without an error dialog.
- [x] 1.6 Rebase on `main`, and check that the diff of this pull request adds no logging API other than `ZacLogger`
      (design D9). Verify with
      `./gradlew test --tests "nl.info.zac.architecture.*"` and `./gradlew detekt`.

## 2. A3: 409 on a concurrent change (pull request 2, PZ-13660)

- [x] 2.1 On the local kind stack, send about 40 `PUT /rest/zaakafhandelparameters/{uuid}` requests at the same time
      for one zaaktype, and record in the pull request the exception chain that the server log shows for the
      requests that got a 500 (design D2).
- [x] 2.2 Add `ERROR_CODE_CONCURRENT_UPDATE("msg.error.concurrent.update")` to `ErrorCode`, and add a branch to
      `RestExceptionMapper.toResponse`, before the fallback, that finds an `OptimisticLockException` (and
      `StaleStateException` if 2.1 shows it) in the exception or its causes and answers 409 at `Level.FINE`
      (design D2, D7). Verify with `./gradlew compileKotlin`.
- [x] 2.3 In `RestExceptionMapperTest`, test a direct `OptimisticLockException` and one wrapped as task 2.1 shows,
      each giving 409 with `{"message":"msg.error.concurrent.update"}`, and test that an unrelated exception
      with a wrapped cause still gives 500. With `LogCapture` on `RestExceptionMapper`, check that a 409 writes one
      `FINE` record `ExceptionMappedToResponse` with `httpStatus` 409, `errorCode` `msg.error.concurrent.update` and
      `errorType`, without `thrown`, and that no part of the message of the wrapped exception appears in the record
      (`containsAnywhere`) (design D9). Verify with
      `./gradlew test --tests "net.atos.zac.app.util.exception.RestExceptionMapperTest"`.
- [x] 2.4 Add `msg.error.concurrent.update` to `src/main/app/src/assets/i18n/nl.json` and `en.json` (design D7).
      Verify with `npx ng test --test-path-patterns=backend-constant-translations` in `src/main/app`.
- [x] 2.5 Repeat the parallel PUTs of task 2.1, and check that every response is 200 or 409, that the 409 responses
      carry `msg.error.concurrent.update`, and that the stored configuration matches one of the 200 requests. Check in
      the JSON log at `FINE` that each 409 has one `ExceptionMappedToResponse` record without a stack trace or SQL.
      Only the optimistic-lock conflicts answer 409: 13 of 40 concurrent first saves still answer 500 on the unique
      constraint `zaaktype_configuration_uuid_zaaktype_key`, which
      [PZ-13685](https://dimpact.atlassian.net/browse/PZ-13685) follows up.
- [x] 2.6 Rebase on `main`, and check that the diff of this pull request adds no logging API other than `ZacLogger`
      (design D9). Verify with `./gradlew test --tests "nl.info.zac.architecture.*"` and `./gradlew detekt`.

## 3. A1 and A2: process definition key checks (pull request 3, PZ-13661)

- [x] 3.1 Add `CmmnService.findCaseDefinition(caseDefinitionKey): CaseDefinition?`, and rewrite `readCaseDefinition`
      on top of it without the stray `%` in its message (design D3). Test both in `CmmnServiceTest`. Verify with
      `./gradlew test --tests "nl.info.zac.flowable.cmmn.CmmnServiceTest"`.
- [x] 3.2 Add `ERROR_CODE_CMMN_CASE_DEFINITION_NOT_FOUND("msg.error.cmmn.case.definition.not.found")` to `ErrorCode`. In
      `ZaaktypeConfigurationBeheerService.checkProcessBindingAndReadChangeability`, before the early return for an
      unchanged binding, throw `InputValidationFailedException` with that code when the engine is CMMN and
      `findCaseDefinition` returns null; leave the BPMN check after the early return (design D3). Its message names only
      the zaaktype UUID and the key. Add no log line, and keep the `ZacLogger` that #8083 gave the class (design
      D9). Verify with `./gradlew compileKotlin`.
- [x] 3.3 In `ZaaktypeConfigurationBeheerServiceTest`, test that an unknown CMMN key is refused with the new code,
      also when the configuration is already bound to it, that a known one is accepted, and that a BPMN key the
      configuration is already bound to is still accepted without a lookup. Verify with
      `./gradlew test --tests "nl.info.zac.admin.ZaaktypeConfigurationBeheerServiceTest"`.
- [x] 3.4 In the unit test `ZaaktypeConfigurationRestServiceTest`, test at the level of the endpoint that
      `createOrUpdateZaaktypeConfiguration` with an unchanged CMMN binding whose case definition is gone throws
      `InputValidationFailedException` with `ERROR_CODE_CMMN_CASE_DEFINITION_NOT_FOUND`, and calls neither
      `toZaaktypeConfiguration` of the converter nor `storeConfiguration`, so no 500 of the converter can follow
      (design D3). The itest cannot cover this case, because the API refuses to create such a binding. Verify with
      `./gradlew test --tests "nl.info.zac.app.admin.ZaaktypeConfigurationRestServiceTest"`.
- [x] 3.5 At the start of `ZaaktypeConfigurationBeheerService.checkProcessBindingAndReadChangeability`, throw
      `InputValidationFailedException` with `ERROR_CODE_VALIDATION_GENERIC` when the key holds a character of
      `\p{Cntrl}`, before any lookup. Add no Bean Validation annotation to `RestProcessDefinition` (design D4). In
      `ZaaktypeConfigurationBeheerServiceTest`, test a NUL and a line feed in a BPMN and a CMMN key, and that neither
      `bpmnService` nor `cmmnService` is called. In `RestExceptionMapperTest`, test that an
      `InputValidationFailedException` with `ERROR_CODE_CMMN_CASE_DEFINITION_NOT_FOUND` gives 400 with one `FINE`
      record (design D9). Verify with `./gradlew test --tests
      "nl.info.zac.admin.ZaaktypeConfigurationBeheerServiceTest" --tests
      "net.atos.zac.app.util.exception.RestExceptionMapperTest"`, and check that the
      `build/generated/openapi/META-INF/openapi/openapi.json` of `./gradlew generateOpenApiSpec` is identical before
      and after the change.
- [x] 3.6 In the itest `ZaaktypeConfigurationRestServiceTest`, add scenarios that store the configuration of a test
      zaaktype with an unknown CMMN key (400 with `msg.error.cmmn.case.definition.not.found`), and with a BPMN key
      holding a NUL character (400 with `msg.error.validation.generic` and no SQL text), and that the
      stored configuration is unchanged after each. Verify with
      `KIND_PORT_OFFSET=2000 ./gradlew itest --tests "nl.info.zac.itest.ZaaktypeConfigurationRestServiceTest"`.
- [x] 3.7 Add `msg.error.cmmn.case.definition.not.found` to `nl.json` and `en.json` (design D7). Verify with
      `npx ng test --test-path-patterns=backend-constant-translations` in `src/main/app`.
- [x] 3.8 Run `scripts/test-data/configure-zaakafhandelparameters.py` against the local kind stack, and check that it
      still configures the zaaktypes without errors.
- [x] 3.9 Rebase on `main`, and check that the diff of this pull request adds no logging API other than `ZacLogger`
      (design D9). Verify with
      `./gradlew test --tests "nl.info.zac.architecture.*"` and `./gradlew detekt`.

## 4. A4: only a zaaktype that is offered for zaak creation (pull request 4, PZ-13662)

This group uses `CmmnService.findCaseDefinition` of task 3.1, so pull request 4 follows pull request 3.

- [x] 4.1 Add `ERROR_CODE_ZAAKTYPE_NOT_OFFERED_FOR_ZAAK_CREATION("msg.error.zaaktype.not.offered.for.zaak.creation")`
      to `ErrorCode` (design D5, D7). Verify with `./gradlew compileKotlin`.
- [x] 4.2 Give `ProcessBinding.isZaaktypeReady` the definition key of the binding, passed by
      `ZaakProcessService.isZaaktypeReady`. In `CmmnProcessBinding`, also require that `findCaseDefinition` finds the
      key; in `BpmnProcessBinding`, require that `findProcessDefinitionByProcessDefinitionKey` finds an active version
      instead of always answering true (design D5). In `EngineProcessBindingsTest`, test both engines with and
      without their definition, and CMMN with a failing inrichtingscheck. Verify with
      `./gradlew test --tests "nl.info.zac.flowable.EngineProcessBindingsTest" --tests
      "nl.info.zac.flowable.ZaakProcessServiceTest"`.
- [x] 4.3 Add `ZaaktypeCreationService` in `nl.info.zac.zaak` with `isSetUpForZaakCreation(zaaktype)`, the zaaktype
      part of the rule of `ZaaktypeRestService`: a configuration that `isValidForZaakCreation`, and `isZaaktypeReady`,
      from cheap to expensive, and `isOfferedForZaakCreation(zaaktype)`, which first requires the zaaktype to be in
      `ztcClientService.listZaaktypen(defaultCatalogus, ZacTime.today())`, the list in which the ZTC decides on
      publicatiestatus and geldigheid since #8190 (design D5). Let `ZaaktypeRestService` keep the user part and call
      `isSetUpForZaakCreation`. Test the service in a new `ZaaktypeCreationServiceTest`, one case per condition. Check
      that the existing `ZaaktypeRestServiceTest` passes against the extracted service, and then let
      it mock the service and keep only the scenarios of the user part ("Unit test one class in isolation"). Verify
      with `./gradlew test --tests "nl.info.zac.zaak.ZaaktypeCreationServiceTest" --tests
      "nl.info.zac.app.zaak.ZaaktypeRestServiceTest"` and
      `./gradlew test --tests "nl.info.zac.architecture.*"` for the layer rules.
- [x] 4.4 Add `assertOfferedForZaakCreation(zaaktype)` to `ZaaktypeCreationService`, which throws
      `InputValidationFailedException` with the new code when `isOfferedForZaakCreation` is false; its message names
      only the zaaktype UUID (design D5, D9). Let `isOfferedForZaakCreation` and `ZaaktypeRestService.readZaaktype`
      share the lookup `findZaaktypeInDefaultCatalogus(uuid)`. In `ZaakRestService.createZaak`, order the checks as:
      read the zaaktype, the `canStartenZaak` policy check, `assertOfferedForZaakCreation`, `assertCanAddBetrokkene`,
      and only then `zgwApiService.createZaak`. In `ZaaktypeCreationServiceTest`, test that a zaaktype that is not
      offered throws the new code. In `ZaakRestServiceTest`, test that a refusal of the service comes before
      `assertCanAddBetrokkene` and before anything is created in Open Zaak, that a user without a start right still
      gets a `PolicyException` and the offer is not checked, and that an offered zaaktype creates the zaak as before.
      Verify with `./gradlew test --tests "nl.info.zac.zaak.ZaaktypeCreationServiceTest" --tests
      "nl.info.zac.app.zaak.ZaakRestServiceTest"`.
- [x] 4.5 Add `msg.error.zaaktype.not.offered.for.zaak.creation` to `nl.json` and `en.json` (design D7). Verify with
      `npx ng test --test-path-patterns=backend-constant-translations` in `src/main/app`.
- [x] 4.6 In the itest `ZaakRestServiceTest`, add a scenario that creates a zaak of a zaaktype that `GET zaaktypen`
      does not list, such as a zaaktype of the itest catalogue without a ZAC configuration, and asserts 400 with
      `msg.error.zaaktype.not.offered.for.zaak.creation` and no new zaak in Open Zaak. If the catalogue has no such
      zaaktype, do this check by hand on the local kind stack and describe it in the pull request. Check that the
      existing list scenarios, which hold all nine zaaktypes that the itests create zaken of, still pass. Verify with
      `KIND_PORT_OFFSET=2000 ./gradlew itest --tests "nl.info.zac.itest.ZaakRestServiceTest"`.
- [ ] 4.7 Run the itest shards in CI, or all itests locally, and check that no itest that creates a zaak now gets a
      400 or a 409 (design D5). Verify with `./gradlew itest` or the green CI run of the pull request.
- [x] 4.8 On the local kind stack, suspend the BPMN process definition of a configured BPMN zaaktype, and check that
      the zaaktype disappears from the create-zaak screen and that `POST /rest/zaken/zaak` for it answers 400 with the
      new code; activate it again afterwards.
- [x] 4.9 Run `scripts/test-data/create-zaak.py` against the local kind stack, and check that it still creates
      zaken.
- [x] 4.10 Rebase on `main`, and check that the diff of this pull request adds no logging API other than `ZacLogger`
      and no new log statement (design D9). Verify with `./gradlew test --tests "nl.info.zac.architecture.*"` and
      `./gradlew detekt`.
- [x] 4.11 Follow ADR 0028: in `assertOfferedForZaakCreation`, keep the 400 with
      `ERROR_CODE_ZAAKTYPE_NOT_OFFERED_FOR_ZAAK_CREATION` for a zaaktype that `findZaaktypeInDefaultCatalogus` does
      not find, and throw a new `ZaaktypeNotSetUpForZaakCreationException`, a `ZacSetupException` with
      `ERROR_CODE_ZAAKTYPE_NOT_SET_UP_FOR_ZAAK_CREATION("msg.error.zaaktype.not.set.up.for.zaak.creation")`, for a
      zaaktype that is not set up for zaak creation, which the mapper answers 409 (design D5, D7). Add its texts to
      `nl.json` and `en.json`, and test each refusal in `ZaaktypeCreationServiceTest`. Verify with
      `./gradlew test --tests "nl.info.zac.zaak.ZaaktypeCreationServiceTest" --tests
      "nl.info.zac.app.zaak.ZaakRestServiceTest"` and `npx ng test --test-path-patterns=backend-constant-translations`
      in `src/main/app`. Repeat the check of task 4.8, which now answers 409 with the new code.

## 5. U3: one save per click (pull request 5, PZ-13663)

- [x] 5.1 In `createZacQueryClient` of `shared/http/query-client.ts`, set the scheduler of `notifyManager` to
      `queueMicrotask` (design D6), so `canSave` of `parameters-edit.component.ts` sees the save as pending before the
      next click. Specs that set another scheduler restore `queueMicrotask`. Verify with `npm run lint` in
      `src/main/app`. Add no `console.*` call (design D9).
- [x] 5.2 In `parameters-edit.component.spec.ts`, test that `user.dblClick` on Opslaan sends one PUT, that Opslaan is
      disabled until the response arrives, and that it is enabled again after a failed save, after which a click
      sends a second PUT. Verify with `npx ng test --test-path-patterns=parameters-edit` in `src/main/app`.
- [x] 5.3 On the local kind stack, double-click Opslaan on the edit screen of a zaaktype configuration, and check in
      the network tab of the browser that one PUT is sent.

## Workflow follow-up

- Propose follow-up stories for the non-goals in `design.md`: optimistic locking with a version column, no exception
  text in 500 responses, the A4 checks for productaanvragen, and the conflict between the 500 rule of
  `configuration-error-classification` and the 409 of `ZacSetupException`; the last can be planned together with
  [PZ-13664](https://dimpact.atlassian.net/browse/PZ-13664).
- Plan [PZ-13664](https://dimpact.atlassian.net/browse/PZ-13664), the 500 of a missing zaaktype configuration
  outside zaak creation, in an OpenSpec change of its own (design D8).
- Archive the change after the fifth pull request is merged, and check that the main specs
  `planitems-leesrecht`, `zaaktype-process-binding`, `configuration-error-classification` and
  `zaaktype-configuration` contain the new requirements.
