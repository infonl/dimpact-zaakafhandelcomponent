All tasks go in one pull request (design D8), branched from `main` as `feature/PZ-13664-...`, with the footer
`Solves PZ-13664`. Before the commit, run `./gradlew spotlessApply detektApply` and fix what `./gradlew detekt` reports.
The change adds no log statement and no logging API other than `ZacLogger` (design D7).

## 1. The rule for a setup gap

- [x] 1.1 Add ADR
      `docs/solution-architecture/decisions/0028-answer-a-gap-in-the-functional-setup-of-a-zaaktype-with-409.md` from
      the template, status `accepted`, decision makers "Team Genève", with the three classes of D1, the options
      500 and 400 of D1, and as Confirmation that `RestExceptionMapperTest` covers the mapping of `ZacSetupException`
      and that the classification of a new exception is not checked automatically. Add its row to the index in
      `README.md`. Verify with `python3 scripts/adr/check-adrs.py --base origin/main`.
- [x] 1.2 Add `ERROR_CODE_ZAAKTYPE_OF_ZAAK_NOT_SET_UP("msg.error.zaaktype.of.zaak.not.set.up")` to `ErrorCode`, and its
      texts of design D2 to `nl.json` and `en.json`. Verify with
      `npx ng test --test-path-patterns=backend-constant-translations` in `src/main/app`.
- [x] 1.3 Let `ZaaktypeConfigurationNotFoundException` extend `ZacSetupException` with
      `ERROR_CODE_ZAAKTYPE_OF_ZAAK_NOT_SET_UP` instead of `ServerErrorException` (design D2). In
      `RestExceptionMapperTest`, test that it is answered with 409, the new error code and one record at `WARNING`.
      Update the existing tests that expect the exception, so that they still pass. Verify with
      `./gradlew test --tests "net.atos.zac.app.util.exception.RestExceptionMapperTest" --tests
      "nl.info.zac.admin.ZaaktypeConfigurationServiceTest" --tests "nl.info.zac.flowable.ZaakProcessServiceTest"`.

## 2. Place 1: SmartDocuments mappings of an unknown zaaktype (404)

- [x] 2.1 Add `RequestedZaaktypeConfigurationNotFoundException(zaaktypeUuid)`, a `RuntimeException` whose message
      names only the UUID, and map it in `RestExceptionMapper` to 404 with
      `ERROR_CODE_ZAAKTYPE_CONFIGURATION_NOT_FOUND` at `Level.FINE` (design D3). Test the mapping in `RestExceptionMapperTest`. Verify with
      `./gradlew test --tests "net.atos.zac.app.util.exception.RestExceptionMapperTest"`.
- [x] 2.2 Throw it from `SmartDocumentsTemplatesService.storeTemplatesMapping` when the zaaktype has no configuration.
      In `SmartDocumentsTemplatesServiceTest`, test that it is thrown and that no mapping is deleted or stored. Verify
      with `./gradlew test --tests "nl.info.zac.smartdocuments.SmartDocumentsTemplatesServiceTest"`.
- [x] 2.3 In the itest `ZaaktypeCmmnConfigurationRestServiceSmartDocumentsTest`, add a scenario that stores mappings
      for a random zaaktype UUID: the response is 404 with the body
      `{"message":"msg.error.zaaktype.configuration.not.found"}`, and the mappings of a configured zaaktype are
      unchanged. Verify with `KIND_PORT_OFFSET=2000 ./gradlew itest --tests
      "nl.info.zac.itest.ZaaktypeCmmnConfigurationRestServiceSmartDocumentsTest"`.

## 3. Places 2 and 3: a zaak whose zaaktype has no configuration (409)

- [x] 3.1 In `PlanItemsRestService.handleIntakeAfronden`, read the configuration before
      `zaakVariabelenService.setOntvankelijk`, and only for a niet-ontvankelijk intake (design D4). In
      `PlanItemsRestServiceTest`, test that a niet-ontvankelijk intake of a zaak whose zaaktype has no configuration
      throws `ZaaktypeConfigurationNotFoundException` without setting the case variable, closing the zaak or starting
      the user event listener, and that an ontvankelijk intake of such a zaak is handled as before. Verify with
      `./gradlew test --tests "nl.info.zac.app.planitems.PlanItemsRestServiceTest"`.
- [x] 3.2 In `ZaakRestServiceTest`, test that updating a zaak whose zaaktype has no configuration throws
      `ZaaktypeConfigurationNotFoundException` after the permission check and before anything is changed in Open Zaak,
      and that a user without the right to change the zaak still gets a `PolicyException` (design D5). Verify with
      `./gradlew test --tests "nl.info.zac.app.zaak.ZaakRestServiceTest"`.

## 4. Integration checks

- [x] 4.1 Run `./gradlew test` and `./gradlew test --tests "nl.info.zac.architecture.*"`, and check that the diff adds
      no logging API other than `ZacLogger` and no new log statement. Verify with the two green runs and `./gradlew
      detekt`.
- [x] 4.2 Run the itest shards in CI, or all itests locally, and check that no itest expected the 500 of a missing
      configuration. Verify with the green CI run of the pull request.
- [x] 4.3 Run `scripts/test-data/create-zaak.py` and `scripts/test-data/configure-zaakafhandelparameters.py` against
      the local kind stack, and check that they still succeed.

## Workflow follow-up

- Archive the change after the implementation pull request is merged, and check that the main spec
  `configuration-error-classification` contains the new requirements.
- Propose follow-up changes that move other setup failures to the rule of the ADR, starting with the 500 of
  `StatusTypeNotFoundException` for a missing eindstatus when a zaak is closed.
