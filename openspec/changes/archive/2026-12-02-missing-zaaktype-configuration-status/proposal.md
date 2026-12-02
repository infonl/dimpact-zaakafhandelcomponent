## Why

A missing zaaktype configuration still gives a 500 at `SEVERE` outside zaak creation
([PZ-13664](https://dimpact.atlassian.net/browse/PZ-13664), a follow-up of finding A4 of
[PZ-13547](https://dimpact.atlassian.net/browse/PZ-13547)). `ZaaktypeConfigurationNotFoundException` is a
`ServerErrorException`, so a beheerder who saves SmartDocuments mappings for an unknown zaaktype, and a behandelaar
who works on a zaak whose zaaktype ZAC does not know, both get the answer for a bug in ZAC. At the same time ZAC has
two rules for a setup gap: `configuration-error-classification` says 500 at `SEVERE`, while `ZacSetupException`
already answers 409 at `WARNING` for a BPMN process definition or task form that cannot be found. This change picks
one rule and applies it to the three places that the ticket names.

| Place | Request | Where the configuration is looked up | Today |
|---|---|---|---|
| 1 | `POST zaakafhandelparameters/{uuid}/smartdocuments-templates-mapping` | `SmartDocumentsTemplatesService.storeTemplatesMapping`, for the zaaktype UUID in the path | 500 |
| 2 | `PATCH zaken/zaak/{uuid}` | `ZaakRestService.assertCanAddBetrokkene`, for the zaaktype of the zaak | 500 |
| 3 | Closing the intake as niet-ontvankelijk (`POST planitems/doUserEventListenerPlanItem`) | `ZaaktypeConfigurationService.readConfiguration`, for the zaaktype of the zaak | 500, after the case variable `ontvankelijk` was set |

## What Changes

- **One rule for a setup gap.** A failure that a functioneel beheerder can fix in the setup of a zaaktype in ZAC,
  such as a missing configuration or a BPMN process definition or task form that cannot be found, is answered with
  409 and an error code, and logged at `WARNING`. A failure that only a deployment or integration configuration can
  cause, such as SmartDocuments being switched off, stays a 500 at `SEVERE`. The existing 409s of
  `ZacSetupException` therefore stay, and a new ADR records the rule.
- **Places 2 and 3** answer 409 with a new error code that tells the behandelaar that the zaaktype of the zaak is not
  set up completely and to contact the functioneel beheerder. At place 3 the configuration is read before the case
  variable `ontvankelijk` is set, so a refused request changes nothing.
- **Place 1** answers 404 with the existing error code `msg.error.zaaktype.configuration.not.found`, because the
  zaaktype UUID comes from the caller. This follows the rule of `configuration-error-classification` for a lookup by
  a caller-supplied value. Nothing is stored or deleted.
- New error code with a Dutch and English text in the frontend.

Out of scope:
- Other failures caused by the setup of a zaaktype, such as the 500 of `StatusTypeNotFoundException` for a missing
  eindstatus when a zaak is closed. The new rule applies to them, but each is moved to it in its own change.
- The A4 checks before a zaak is created from a productaanvraag; that path does not answer a REST request.
- Hiding the exception message in error responses.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `configuration-error-classification`: a gap in the functional setup of a zaaktype is answered with 409 at
  `WARNING` instead of 500 at `SEVERE`; the requirement for misconfiguration-only server errors is narrowed to
  deployment and integration configuration. A lookup of a zaaktype configuration by a caller-supplied zaaktype UUID
  answers 404, and a zaak whose zaaktype has no configuration is answered with 409 when it is updated or its intake
  is closed as niet-ontvankelijk.

## Impact

- Backend: `ZaaktypeConfigurationNotFoundException` (becomes a `ZacSetupException`), a new exception for the
  caller-supplied lookup, `SmartDocumentsTemplatesService`, `ZaakRestService`, `PlanItemsRestService`,
  `RestExceptionMapper`, `ErrorCode`.
- Frontend: new keys in `src/main/app/src/assets/i18n/nl.json` and `en.json`. The error dialog already shows the
  text of the error code of a 404 and a 409.
- REST: same paths and payloads. Place 1 answers 404 and places 2 and 3 answer 409 where they answered 500. The
  OpenAPI spec does not change. The scripts in `scripts/test-data/` only use configured zaaktypes; they are run once
  to confirm.
- A new ADR, "Answer a gap in the functional setup of a zaaktype with 409", in
  `docs/solution-architecture/decisions`, because it changes how ZAC classifies exceptions.
- Logging follows the rules that PR #8084 enforces: only `ZacLogger` with typed `LogEvent`s. `RestExceptionMapper`
  already logs each failure once, so the change adds no log statements.
- No database migration.
- One implementation pull request, `Solves PZ-13664`.
