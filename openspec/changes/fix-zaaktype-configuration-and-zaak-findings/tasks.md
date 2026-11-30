Each group is one pull request (design D8), branched from `main` and named `feature/PZ-XXX-...` after its own
subtask of PZ-13547. Before each commit, run `./gradlew spotlessApply detektApply` and fix what `./gradlew detekt`
reports (backend), or `npm run lint` in `src/main/app` (frontend).

## 1. A5: plan item rights (pull request 1)

- [ ] 1.1 In `PlanItemsRestService.listHumanTaskPlanItems` and `listUserEventListenerPlanItems`, read the zaak first
      and call `assertPolicy(policyService.readZaakRechten(zaak, loggedInUserInstance.get()).canLezen)` before
      the plan items are listed from Flowable (design D1). Verify with `./gradlew compileKotlin`.
- [ ] 1.2 In `readHumanTaskPlanItem`, read the zaak of the plan item and make the same check before the plan item is
      converted (design D1). Verify with `./gradlew compileKotlin`.
- [ ] 1.3 In `PlanItemsRestServiceTest` (unit), test for each of the three endpoints that a user without `canLezen`
      gets a `PolicyException` and that `cmmnService` lists or converts no plan items, and that a user with
      `canLezen` gets the plan items as before. Verify with
      `./gradlew test --tests "nl.info.zac.app.planitems.PlanItemsRestServiceTest"`.
- [ ] 1.4 In the itest `PlanItemsRestServiceTest`, call the three endpoints for the zaak of test zaaktype 3 as a user
      without a role for that zaaktype, such as `BEHANDELAAR_2` in `ZaakRestServiceTest` (check that this user has
      none for zaaktype 3), and assert 403 with `msg.error.server.forbidden`. Verify with
      `KIND_PORT_OFFSET=2000 ./gradlew itest --tests "nl.info.zac.itest.PlanItemsRestServiceTest"`.
- [ ] 1.5 On the local kind stack, open a zaak as a raadpleger and as a behandelaar, and check that the zaak menu and
      starting a task work as before, without an error dialog.

## 2. A3: 409 on a concurrent change (pull request 2)

- [ ] 2.1 On the local kind stack, send about 40 `PUT /rest/zaakafhandelparameters/{uuid}` requests at the same time
      for one zaaktype, and record in the pull request the exception chain that the server log shows for the
      requests that got a 500 (design D2).
- [ ] 2.2 Add `ERROR_CODE_CONCURRENT_UPDATE("msg.error.concurrent.update")` to `ErrorCode`, and add a branch to
      `RestExceptionMapper.toResponse`, before the fallback, that finds an `OptimisticLockException` (and
      `StaleStateException` if 2.1 shows it) in the exception or its causes and answers 409 at `Level.FINE`
      (design D2, D7). Verify with `./gradlew compileKotlin`.
- [ ] 2.3 In `RestExceptionMapperTest`, test a direct `OptimisticLockException` and one wrapped as task 2.1 shows,
      each giving 409 with `{"message":"msg.error.concurrent.update"}`, and test that an unrelated exception
      with a wrapped cause still gives 500. Verify with
      `./gradlew test --tests "net.atos.zac.app.util.exception.RestExceptionMapperTest"`.
- [ ] 2.4 Add `msg.error.concurrent.update` to `src/main/app/src/assets/i18n/nl.json` and `en.json` (design D7).
      Verify with `npx ng test --test-path-patterns=backend-constant-translations` in `src/main/app`.
- [ ] 2.5 Repeat the parallel PUTs of task 2.1, and check that every response is 200 or 409, that the 409 responses
      carry `msg.error.concurrent.update`, and that the stored configuration matches one of the 200 requests.

## 3. A1 and A2: process definition key checks (pull request 3)

- [ ] 3.1 Add `CmmnService.findCaseDefinition(caseDefinitionKey): CaseDefinition?`, and rewrite `readCaseDefinition`
      on top of it without the stray `%` in its message (design D3). Test both in `CmmnServiceTest`. Verify with
      `./gradlew test --tests "nl.info.zac.flowable.cmmn.CmmnServiceTest"`.
- [ ] 3.2 Add `ERROR_CODE_CMMN_CASE_DEFINITION_NOT_FOUND("msg.error.cmmn.case.definition.not.found")` to `ErrorCode`.
      In `ZaaktypeConfigurationBeheerService.checkProcessBindingAndReadChangeability`, after the early return for an
      unchanged binding, throw `InputValidationFailedException` with that code when the engine is CMMN and
      `findCaseDefinition` returns null (design D3). Verify with `./gradlew compileKotlin`.
- [ ] 3.3 In `ZaaktypeConfigurationBeheerServiceTest`, test that an unknown CMMN key is refused with the new code, a
      known one is accepted, and an unknown CMMN key that the configuration is already bound to is accepted. Verify
      with `./gradlew test --tests "nl.info.zac.admin.ZaaktypeConfigurationBeheerServiceTest"`.
- [ ] 3.4 Add `@field:Pattern(regexp = "[^\\p{Cntrl}]+")` to `RestProcessDefinition.key` (design D4). Verify with
      `./gradlew compileKotlin`.
- [ ] 3.5 In the itest `ZaaktypeConfigurationRestServiceTest`, add scenarios that store the configuration of a test
      zaaktype with an unknown CMMN key (400 with `msg.error.cmmn.case.definition.not.found`), and with a BPMN key
      holding a NUL character (400 with a `parameterViolations` entry on the key and no SQL text), and that the
      stored configuration is unchanged after each. Verify with
      `KIND_PORT_OFFSET=2000 ./gradlew itest --tests "nl.info.zac.itest.ZaaktypeConfigurationRestServiceTest"`.
- [ ] 3.6 Add `msg.error.cmmn.case.definition.not.found` to `nl.json` and `en.json` (design D7). Verify with
      `npx ng test --test-path-patterns=backend-constant-translations` in `src/main/app`.
- [ ] 3.7 Run `scripts/test-data/configure-zaakafhandelparameters.py` against the local kind stack, and check that it
      still configures the zaaktypes without errors.

## 4. A4: checks before a zaak is created (pull request 4)

- [ ] 4.1 Add `ERROR_CODE_ZAAKTYPE_HAS_NO_STATUSTYPE_INTAKE("msg.error.zaaktype.has.no.statustype.intake")` to
      `ErrorCode`, and the `ZacSetupException` subclasses `StatustypeIntakeNotFoundException` and
      `CmmnCaseDefinitionNotFoundException`, the latter with the code of task 3.2 (design D5, D7). Verify with
      `./gradlew compileKotlin`.
- [ ] 4.2 Add `checkCanStart(zaaktype, definitionKey)` to `ProcessBinding`, and implement it in `CmmnProcessBinding`
      (case definition and statustype Intake) and `BpmnProcessBinding` (active process definition) (design D5).
      Test both implementations in `EngineProcessBindingsTest`, with and without the case definition, the statustype
      and the active process definition. Verify with
      `./gradlew test --tests "nl.info.zac.flowable.EngineProcessBindingsTest"`.
- [ ] 4.3 Add `ZaakProcessService.checkCanStart(zaaktypeConfiguration, zaaktype)`, which reads the binding and
      delegates to the binding of its engine (design D5). Test it in `ZaakProcessServiceTest`, also for a
      configuration without a binding. Verify with
      `./gradlew test --tests "nl.info.zac.flowable.ZaakProcessServiceTest"`.
- [ ] 4.4 In `ZaakRestService.createZaak`, read the configuration (throwing the existing
      `ZaaktypeConfigurationNotFoundException` when there is none) and call `checkCanStart` after the policy and input
      checks and before `zgwApiService.createZaak`. Pass the configuration to `startZaak` (design D5). Verify with
      `./gradlew compileKotlin`.
- [ ] 4.5 In `ZaakRestServiceTest`, test that a zaaktype without a configuration, a CMMN zaaktype without statustype
      Intake, and a zaaktype whose engine cannot start the process each throw before `zgwApiService.createZaak` is
      called, and that nothing else is created. Verify with
      `./gradlew test --tests "nl.info.zac.app.zaak.ZaakRestServiceTest"`.
- [ ] 4.6 Add `msg.error.zaaktype.has.no.statustype.intake` to `nl.json` and `en.json` (design D7). Verify with
      `npx ng test --test-path-patterns=backend-constant-translations` in `src/main/app`.
- [ ] 4.7 Check whether the itest catalogue has a CMMN-bound zaaktype without statustype Intake. If it has, add an
      itest that creating a zaak of it answers 409 with `msg.error.zaaktype.has.no.statustype.intake` and that the
      zaak list in Open Zaak has no new zaak. If it has not, do this check by hand on the local kind stack, with a
      zaaktype published without that statustype, and describe it in the pull request.
- [ ] 4.8 Run `scripts/test-data/create-zaak.py` against the local kind stack, and check that it still creates
      zaken.

## 5. U3: one save per click (pull request 5)

- [ ] 5.1 In `parameters-edit.component.ts`, add the `isSaving` signal, the early return and its update in `opslaan()`,
      and set it back in `onSettled`. Include `!isSaving()` in `canSave` (design D6). Verify with `npm run lint` in
      `src/main/app`.
- [ ] 5.2 In `parameters-edit.component.spec.ts`, test that `user.dblClick` on Opslaan sends one PUT, that Opslaan is
      disabled until the response arrives, and that it is enabled again after a failed save, after which a click
      sends a second PUT. Verify with `npx ng test --test-path-patterns=parameters-edit` in `src/main/app`.
- [ ] 5.3 On the local kind stack, double-click Opslaan on the edit screen of a zaaktype configuration, and check in
      the network tab of the browser that one PUT is sent.

## Workflow follow-up

- Create a subtask of PZ-13547 for each of the five pull requests, so each pull request can say `Solves PZ-XXX`.
- Propose follow-up stories for the non-goals in `design.md`: optimistic locking with a version column, no exception
  text in 500 responses, and the A4 checks for productaanvragen.
- Archive the change after the fifth pull request is merged, and check that the main specs
  `planitems-leesrecht`, `zaaktype-process-binding`, `configuration-error-classification` and
  `zaaktype-configuration` contain the new requirements.
