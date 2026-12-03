# Design

## Context

See proposal.md - Why. The current state, per path that closes a zaak or sets its brondatum:

| Path | Process model | Brondatum today |
|---|---|---|
| 'Zaak afhandelen' user event listener (`PlanItemsRestService.handleZaakAfhandelen`) | CMMN | optional, passed to `ZgwApiService.closeZaak` |
| 'Zaak afsluiten' after heropenen (`PATCH /rest/zaken/zaak/{uuid}/afsluiten`) | both | optional, passed to `ZgwApiService.closeZaak` |
| Service task `UpdateZaakJavaDelegate` with `resultaattypeOmschrijving` | BPMN | not possible: `closeZaak(zaak, uuid, TOELICHTING)` |
| 'Brondatum zetten' (`PUT /rest/zaken/zaak/{uuid}/brondatum`, `ZaakBrondatumRestService`) | both | sets the eigenschap on a closed zaak |

- `ZgwApiService.closeZaak` calls `processBrondatumProcedure` before it closes the zaak. For afleidingswijze
  `EIGENSCHAP` it does nothing when the brondatum is `null`; otherwise it refuses a brondatum before the einddatum (or
  before today for an open zaak) with `ERROR_CODE_BRONDATUM_CANNOT_BE_BEFORE_END_DATE` and upserts the zaakeigenschap
  named in `datumkenmerk`. For other afleidingswijzen it does nothing and Open Zaak derives the dates.
- So a BPMN process that closes a zaak with an 'Eigenschap' resultaattype already leaves the vernietigingsdatum empty,
  and a 'negatief' resultaat with afleidingswijze 'Afgehandeld' already gets einddatum + bewaartermijn from Open Zaak.
  What is missing is a way for the process to give a brondatum when it is known at closing time, and tests that prove
  the BPMN path.
- The frontend menu item 'Brondatum zetten' (`zaak-view-menu.builder.ts`) depends only on `rechten.canBrondatumZetten`
  and `hasAfleidingswijzeBrondatumEigenschap(zaak)`, not on `isProcesGestuurd`. The policy `brondatum_zetten` in
  `zaak-rechten.rego` depends on a closed zaak, no brondatum yet and the recordmanager role, not on the process model.
  The plan item queries that gate the action section return empty lists for a BPMN zaak, so the menu is built.
- The person who started this run added: CMMN and BPMN are only the process model under a zaak, nothing more. The
  design therefore adds no BPMN-only rule; it makes the BPMN close path take the same input as the CMMN one.

## Goals / Non-Goals

**Goals:**

- A BPMN process can close a zaak with or without a brondatum, with the same validation as the CMMN dialog.
- Tests prove the acceptance criteria of PZ-9862/PZ-9863 for a zaak of a BPMN zaaktype.

**Non-Goals:**

- No change to the 'Brondatum zetten' action, its dialog, its REST endpoint or its policy.
- No support for afleidingswijzen 'Ander datumkenmerk' and 'Zaakobject' (the inrichtingscheck reports them).
- No change for afleidingswijze 'Vervaldatum besluit' (reopen, edit besluit, close again stays the way).
- No limits on combinations of resultaattype and selectielijstitem in the zaaktype configuration (the item asks for
  none).

## Decisions

### D1: An optional `brondatum` field on `UpdateZaakJavaDelegate`

Add `var brondatum: Expression? = null` next to `resultaattypeOmschrijving`. When the zaak is closed
(`resultaattypeOmschrijving` resolves to a value), resolve `brondatum`; pass the date as `brondatum` to
`ZgwApiService.closeZaak`. A missing field, a `null` value or a blank string means no brondatum.

The field accepts what a BPMN process holds as a date: a `LocalDate`, a `java.util.Date`, or a string that is an ISO
date (`yyyy-MM-dd`) or an ISO date-time with offset (the format the form.io date fields store, which
`resolveValueAsZonedDateTime` already parses). A date-time is converted to a date in the ZAC time zone (`ZacTime`).
Any other value is a configuration error of the process: the delegate throws, and Flowable rolls back the task
completion, as it does for an unknown `resultaattypeOmschrijving`.

Alternatives considered:
- A new delegate (for example `CloseZaakWithBrondatumDelegate`): rejected, two delegates that close a zaak drift apart,
  and process designers would need to rebuild existing processes.
- Read a fixed process variable (for example `ZK_Brondatum`) without a field: rejected, the other delegate inputs are
  fields with expressions, and a field keeps the process definition explicit.
- Ignore the brondatum for BPMN and rely only on 'Brondatum zetten' afterwards: rejected, a CMMN zaak can give the
  brondatum at closing time; the run guidance asks for the same behaviour for every process model.

### D2: Validation stays in `ZgwApiService.processBrondatumProcedure`

The delegate does not validate the date itself. `closeZaak` already refuses a brondatum before today for an open zaak
and ignores it for afleidingswijzen other than 'Eigenschap'. `InputValidationFailedException` is not a
`ZgwValidationErrorException`, so the delegate does not wrap it; it reaches the REST call that completed the user task,
and the user sees the existing error text. One rule for every path keeps CMMN and BPMN equal.

### D3: Tests per layer of the stack

- Unit: `UpdateZaakJavaDelegateTest` gets scenarios for no field, an empty value, a `LocalDate`, an ISO date string, an
  ISO date-time string and an unsupported value.
- Integration: a new itest (for example `BpmnZaakBrondatumArchiveTest` in `src/itest/kotlin/nl/info/zac/itest/bpmn`)
  closes BPMN zaken through a process and checks Open Zaak: 'Eigenschap' without brondatum (no archiefactiedatum),
  'Eigenschap' with brondatum (archiefactiedatum = brondatum + bewaartermijn), then `PUT .../brondatum` as
  recordmanager on the first zaak (archiefactiedatum set, resultaat unchanged), and 'Afgehandeld' (archiefactiedatum =
  einddatum + bewaartermijn).
- Frontend: a spec in `zaak-view-menu.builder.spec.ts` that a closed zaak with `isProcesGestuurd: true`,
  `canBrondatumZetten: true` and afleidingswijze 'eigenschap' gets the 'Brondatum zetten' item, and does not get it when
  `canBrondatumZetten` is false.

### D4: Itest seed data: a BPMN zaaktype with archiving resultaattypes

The BPMN test zaaktypes in `scripts/kind/seed/openzaak/database/` have only resultaattypes with afleidingswijze
'Afgehandeld'. Add to one BPMN test zaaktype a resultaattype with afleidingswijze 'Eigenschap' (with its eigenschap,
for example `brondatum`, as `ZAAKTYPE_CMMN_TEST_4` has) and use an existing 'Afgehandeld' resultaattype for the
negatief case. Choose the zaaktype whose existing itests do not assert the number or names of its resultaattypes, or
add a new BPMN test zaaktype when every one does. Add a small itest BPMN process (in `src/itest/resources/bpmn/`) whose
close service task takes `resultaattypeOmschrijving` and `brondatum` from process variables that the itest sets
through the task form data, as `itProcessDefinition.bpmn` does with `ZK_Result`.

### D5: One code layer

Backend change, docs, itest, seed data and the frontend spec are small and belong together; one pull request is easy
to review. The frontend spec only guards existing behaviour.

## Risks / Trade-offs

- [A process gives a date-time near midnight in another offset] → convert with `ZacTime`'s zone, the same zone the
  brondatum checks use; unit test it.
- [New seed resultaattype changes counts that other itests assert] → D4: pick a zaaktype without such assertions, or a
  new one; run the itests of that zaaktype.
- [`InputValidationFailedException` from a service task leaves a half-done task] → Flowable rolls back the whole
  transaction of the task completion; the itest checks the zaak stays open after a refused brondatum.

## Migration Plan

None. The field is optional; existing process definitions behave as before. Rollback is a revert.

## Assumptions

- PZ-12617 asks for parity with the accepted CMMN behaviour of PZ-9862 and PZ-9863 (and PZ-12608, the brondatum in the
  past for 'Brondatum zetten'); it adds no new archiving rule.
- The acceptance criterion "the button 'Brondatum zetten' is shown the same way as for CMMN" is already met by the code
  on main (see Context); the change locks it with tests instead of changing the frontend.
- "Look at the einddatum instead of the brondatum when closing a zaak" means the existing check that a brondatum may
  not be before the einddatum (today when closing); it applies unchanged to BPMN.
- The field name is `brondatum`, in line with the REST field and the dialog; the BPMN guide documents it.
- The test zaaktype on the test environment (with the process 'Aanvraag Gebiedsverbod') is not part of this
  repository; the itest uses its own BPMN zaaktype and process.
- No frontend change apart from a spec; no design is linked and none is needed.
