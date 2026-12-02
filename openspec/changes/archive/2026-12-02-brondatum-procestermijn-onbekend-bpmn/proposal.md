# Proposal

## Why

PZ-9862 and PZ-9863 made it possible to close a zaak whose procestermijn is unknown without a vernietigingsdatum,
and to let the recordmanager set the brondatum later with 'Brondatum zetten'. That was built and accepted for zaken
that run on a CMMN case model. The process model under a zaak (CMMN or BPMN) should not change how ZAC handles the
archiving dates, but a BPMN process closes a zaak through a service task that cannot pass a brondatum, and nothing
checks that the brondatum rules hold for a zaak that a BPMN process closed (PZ-12617).

## What Changes

- The BPMN service task that closes a zaak (`UpdateZaakJavaDelegate`) gets an optional `brondatum` field. When the
  process gives a date, ZAC writes it the same way as the CMMN 'Zaak afhandelen' dialog does; when the field is
  absent or empty, the zaak is closed without a brondatum, so the vernietigingsdatum of a resultaattype with
  afleidingswijze 'Eigenschap' stays empty.
- The rules for the brondatum when a zaak is closed are the same for every process model: the brondatum is optional,
  and it may not be before the day the zaak is closed (its einddatum).
- 'Brondatum zetten' for the recordmanager works the same on a closed zaak of a BPMN zaaktype as on a closed zaak of
  a CMMN zaaktype. The action already has no condition on the process model; this change adds tests that keep it so.
- A zaak with a 'negatief' resultaat (afleidingswijze 'Afgehandeld') that a BPMN process closes gets its
  vernietigingsdatum from einddatum + bewaartermijn, as for CMMN. Open Zaak already does this; the change adds an
  integration test for the BPMN path.
- The BPMN guide documents the new `brondatum` field.
- No change to the REST API, the policy, the database or the configuration of zaaktypes.

## Capabilities

### New Capabilities

- `zaak-brondatum`: how ZAC sets the brondatum of a zaak when the zaak is closed and afterwards by the
  recordmanager, independent of the process model (CMMN or BPMN) that runs the zaak.

### Modified Capabilities

None.

## Impact

- Backend: `net.atos.zac.flowable.delegate.UpdateZaakJavaDelegate` (new optional field), possibly a small helper in
  `ExpressionExtensions.kt`; `ZgwApiService.closeZaak` is reused without change.
- Tests: `UpdateZaakJavaDelegateTest`; a new integration test that closes a BPMN zaak with and without a brondatum and
  sets the brondatum afterwards; seed data in `scripts/kind/seed/openzaak` for a BPMN test zaaktype with a
  resultaattype with afleidingswijze 'Eigenschap'; a frontend spec for the zaak menu of a closed process-driven zaak.
- Docs: `docs/manuals/bpmn-guide/README.md`.
- Existing BPMN process definitions keep working: the new field is optional.
