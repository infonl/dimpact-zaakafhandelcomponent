## Context

See `proposal.md` for the failure and its exception chain. The current state that shapes the approach:

- `PUT zaakafhandelparameters/{uuid}` stores the configuration of both engines through
  `ZaaktypeConfigurationBeheerService.storeConfiguration`, which sets the `id` of an existing configuration of the
  zaaktype version, or leaves it `null` so that `ZaaktypeConfigurationRepository.store` persists a new one. The
  insert of two concurrent first saves runs in two transactions; the second blocks on the unique index until the
  first commits, and then fails.
- The failure surfaces at the commit of the JTA transaction, after the REST method returned, as a
  `jakarta.transaction.RollbackException` with an `org.hibernate.exception.ConstraintViolationException` and a
  `PSQLException` in its causes. Only `RestExceptionMapper` sees it, not the service.
- `RestExceptionMapper` already has a branch, from A3 (PR #8188), that finds an `OptimisticLockException` anywhere in
  the cause chain with `isOrIsCausedBy` and answers 409 `ERROR_CODE_CONCURRENT_UPDATE` at `Level.FINE`.
  `logMappedException` logs a 4xx with only the class name of the exception, without its message or stack trace.
- The unique constraint on `zaaktype_configuration.zaaktype_uuid` is named
  `zaaktype_configuration_uuid_zaaktype_key`. No migration names it: V85 creates the table with
  `LIKE zaaktype_cmmn_configuration INCLUDING ALL`, and PostgreSQL generates the name. Flyway runs the same
  migrations on every database, so the name is the same everywhere.
- The one-to-one child tables of a configuration have unique constraints of their own, but a first save that loses
  fails on the insert of the configuration row, before any child row.

## Goals / Non-Goals

**Goals:**
- Every response to a concurrent first save is 200 or 409, as for a concurrent change of a stored configuration.
- No constraint violation other than this one changes its answer.

**Non-Goals:**
- The race between a first save through REST and the configuration that `upsertConfiguration` creates for a new
  zaaktype version from a notification. That path answers no beheerder; it keeps its current behaviour.
- A version column for optimistic locking, which would also catch two saves made one after the other from stale
  pages.

## Decisions

### D1. Map the violation of exactly this constraint, anywhere in the cause chain, to the 409 of A3

`RestExceptionMapper.toResponse` gets a branch next to the `OptimisticLockException` branch. It walks the exception
and its causes, as `isOrIsCausedBy` does, and matches a `java.sql.SQLException` with SQLState `23505`
(`unique_violation`) whose message names the constraint on the zaaktype UUID of a zaaktype configuration in double
quotes on its first line, compared without case. It answers the same response as A3: 409,
`ERROR_CODE_CONCURRENT_UPDATE`, `Level.FINE`, no exception message in the body. The frontend already shows the text
of that code, which tells the beheerder that nothing was stored and to reload the page.

The constraint name is a constant in the companion object of `ZaaktypeConfiguration`, with a KDoc that says that
PostgreSQL generated it in V85 and that a migration that renames it must change the constant.

Alternatives:
- Treat every unique-constraint violation as a concurrent change. That hides real input errors behind a 409, as the
  ticket warns.
- Upsert, so that the second first save updates the configuration of the first. That silently overwrites the first
  beheerder's configuration, the "last write wins" that A3 makes visible.
- Flush in `storeConfiguration` and turn the violation into a domain exception there. It moves the handling to the
  service, but it adds a flush and a catch of a persistence exception to the service, and the transaction is
  rollback-only after the failed flush anyway. The mapper already handles the comparable case of A3.
- Match Hibernate's `org.hibernate.exception.ConstraintViolationException` and read its `constraintName`. Hibernate
  ORM is not on the compile classpath of ZAC; WildFly provides it at runtime only. Adding `hibernate-core` as a
  `providedCompile` dependency couples the REST layer to a Hibernate API for one check, where the JDK type in the
  same chain carries the same information.
- Lock before the lookup, for example with a PostgreSQL advisory lock on the zaaktype UUID. It prevents the
  conflict instead of reporting it, but it adds a lock to every save for a race that only two beheerders who start
  at the same moment hit, and the second would then overwrite the first, as with an upsert.

### D2. Read the constraint name from the message of the database

PostgreSQL reports a unique violation with SQLState `23505` and puts the name of the constraint in double quotes on
the first line of its message, also when the server translates the rest of the message. The lines after it, such as
`Detail`, can hold the duplicate key value, which is user data, so the match reads only the first line. The JDBC
driver passes both on in the `SQLException` (`PSQLException`) at the end of the chain. The match needs only the JDK
type, so it does not depend on the JDBC driver or on Hibernate. The first check on the local stack records the message
in the chain, as A3 did for its exception chain, and confirms that it names the constant.

### D3. Tests

- Unit, `RestExceptionMapperTest`: a `RollbackException` that wraps a `PersistenceException` with an
  `SQLException` with SQLState `23505` and the message of PostgreSQL for the constraint, as the ticket shows, gives
  409 with `{"message":"msg.error.concurrent.update"}` and one `FINE` record without `thrown` and without the SQL
  text; the same chain with another constraint name, or with another SQLState, gives the answer it gave before, a
  500.
- Local stack: repeat the 40 concurrent first saves of a zaaktype version without configuration, and check that
  every response is 200 or 409, that the stored configuration matches one of the 200 requests, and that the server
  log holds no `SEVERE` record for them.
- No itest: two requests that conflict on the commit of the first are not reproducible in a stable way in the itest
  suite. The unit test fixes the mapping, and the local check confirms the real chain.

### D4. Logging follows the rules that PR #8084 enforces

The change adds no log statement. `RestExceptionMapper` logs the 409 once at `FINE`, with the class name of the
outer exception only, so neither the SQL nor the duplicate key value reaches the log.

## Risks / Trade-offs

- [A future migration renames the constraint, and the 409 silently becomes a 500 again] → The KDoc of the constant
  names V85, so a reviewer of such a migration sees it. The unit test only pins the constant, not the name in the
  database; the local check of D3 confirms the name in the database.
- [A future PostgreSQL or JDBC driver version reports the constraint differently] → The mapping falls back to the
  current 500, which is no worse than today. SQLState `23505` is part of the SQL standard, and PostgreSQL has quoted
  the constraint name in this message for many major versions.

## Migration Plan

No data migration. Rollback is a redeploy of the previous version.
