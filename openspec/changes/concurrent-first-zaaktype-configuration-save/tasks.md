All tasks go in one pull request, branched from `main` as `feature/PZ-13685-...`, with the footer `Solves PZ-13685`.
Before the commit, run `./gradlew spotlessApply detektApply` and fix what `./gradlew detekt` reports. The change adds
no log statement and no logging API other than `ZacLogger` (design D4).

## 1. Map the conflict of a concurrent first save to 409

- [x] 1.1 Add the constant with the constraint name `zaaktype_configuration_uuid_zaaktype_key` to the companion object
      of `ZaaktypeConfiguration`, with a KDoc that says that PostgreSQL generated the name in V85 and that a migration
      that renames the constraint must change the constant (design D1). Verify with `./gradlew compileKotlin`.
- [x] 1.2 Add a branch to `RestExceptionMapper.toResponse`, next to the `OptimisticLockException` branch, that finds
      a `java.sql.SQLException` with SQLState `23505` whose first message line names that constraint in double quotes,
      compared without case, in the exception or its causes, and answers 409 with `ERROR_CODE_CONCURRENT_UPDATE` at
      `Level.FINE` (design D1, D2). In `RestExceptionMapperTest`, test the chain of the ticket: a `RollbackException`
      that wraps a `PersistenceException` with such an `SQLException`: 409 with
      `{"message":"msg.error.concurrent.update"}`, one `FINE` record without `thrown`, and no part of the SQL text or
      the duplicate key in the record (`containsAnywhere`). Test that the same chain with another constraint name,
      and one with the constraint name but another SQLState, still give a 500 at `SEVERE`. Verify with
      `./gradlew test --tests "net.atos.zac.app.util.exception.RestExceptionMapperTest"`.

## 2. Checks

- [x] 2.1 Build the image and deploy it to the local kind stack. Create a zaaktype version without configuration with
      `scripts/test-data/create-zaaktypes.py --count 1 --skip-config`, and send about 40
      `PUT /rest/zaakafhandelparameters/{uuid}` requests at the same time that bind it for the first time to the CMMN
      model `generiek-zaakafhandelmodel`. Check that every response is 200 or 409, that each 409 carries
      `msg.error.concurrent.update`, that the stored configuration matches one of the 200 requests, and that the
      server log holds no `SEVERE` record for these requests. WildFly's transaction manager and Hibernate still log a
      `WARN` per conflict with the PostgreSQL message and the insert statement with placeholders, as they do for the
      conflicts of A3; ZAC does not write these records. Record in the pull request the
      message of the `SQLException` in the chain, and the counts of 200 and 409 (design D2, D3). Repeat with a new
      zaaktype version when every response is 200, until at least one 409 is seen.
- [x] 2.2 Run `./gradlew test` and `./gradlew test --tests "nl.info.zac.architecture.*"`, and check that the diff adds
      no logging API other than `ZacLogger` and no new log statement. Verify with the two green runs and
      `./gradlew detekt`.
- [ ] 2.3 Run the itest shards in CI, or all itests locally, and check that no itest changed its result. Verify with
      the green CI run of the pull request.

## Workflow follow-up

- Archive the change after the implementation pull request is merged, and check that the main spec
  `configuration-error-classification` contains the new requirements.
