## Why

When two beheerders store the configuration of a zaaktype version that has no configuration yet, at the same time,
the second save still gets a 500 ([PZ-13685](https://dimpact.atlassian.net/browse/PZ-13685)), a follow-up of A3 of
[PZ-13547](https://dimpact.atlassian.net/browse/PZ-13547). PR #8188 (PZ-13660) answers a concurrent change of a
stored configuration with 409 `msg.error.concurrent.update`, but its reproduction of 40 concurrent first saves still
gave 13 responses with a 500 and "ARJUNA016053: Could not commit transaction.".

`ZaaktypeConfigurationBeheerService.storeConfiguration` looks up the configuration and persists a new one when there
is none. Two concurrent transactions both find none and both insert; the second fails on the unique constraint
`zaaktype_configuration_uuid_zaaktype_key` on `zaaktype_uuid`. That failure is not an `OptimisticLockException`, so
`RestExceptionMapper` answers 500 at `SEVERE`:

```
jakarta.transaction.RollbackException: ARJUNA016053: Could not commit transaction.
  -> org.hibernate.exception.ConstraintViolationException: could not execute statement
    -> org.postgresql.util.PSQLException: duplicate key value violates unique constraint "zaaktype_configuration_uuid_zaaktype_key"
```

## What Changes

- A save of a zaaktype configuration that loses to a concurrent first save of the configuration of the same zaaktype
  version is answered with 409 and `msg.error.concurrent.update`, logged at `FINE` without its stack trace, as A3
  already does for a concurrent change of a stored configuration. The frontend already tells the beheerder that
  nothing was stored and to reload the page. Nothing of the losing request is stored.
- Only a violation of the unique constraint on the zaaktype UUID of a zaaktype configuration is answered this way.
  Every other constraint violation keeps its current answer, so a real input error is not hidden behind a 409.

Out of scope:
- Letting the second first save update the configuration of the first. That silently overwrites the first
  beheerder's configuration, which A3 makes visible with a 409.
- Optimistic locking with a version column, a non-goal of A3 that is still open.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `configuration-error-classification`: a first save of a zaaktype configuration that conflicts with a concurrent
  first save of the configuration of the same zaaktype version is answered with 409, and other constraint
  violations keep their answer.

## Impact

- Backend: `RestExceptionMapper`, and a constant with the constraint name next to the `ZaaktypeConfiguration`
  entity. No other code path changes.
- REST: same paths and payloads. `PUT zaakafhandelparameters/{uuid}`, which stores the configuration of both
  engines, can answer 409 where it answered 500. The OpenAPI spec does not change. The frontend and its texts do
  not change.
- No database migration: the constraint already exists, with the same name on every database, because Flyway
  creates the table with the same migration everywhere.
- No new ADR: the change applies the rule of A3, and follows the logging rules that PR #8084 enforces;
  `RestExceptionMapper` already logs each failure once, so the change adds no log statement.
- One implementation pull request, `Solves PZ-13685`.
