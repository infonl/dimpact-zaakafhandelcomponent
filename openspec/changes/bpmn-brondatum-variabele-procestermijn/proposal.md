## Why

A zaak with a procestermijn 'bekend – variabele periode' (for example a gebiedsverbod of 1, 6 or 12 months) must
start its bewaartermijn after that period, so the behandelaar must give the brondatum when the BPMN process closes
the zaak. PR #8203 (PZ-12617) lets `UpdateZaakJavaDelegate` pass a brondatum, but a form.io form cannot yet show a
brondatum field with the definitie as label, a malformed brondatum fails with a technical error, and a brondatum for
another afleidingswijze is dropped without a trace. PZ-12615 closes those gaps so that the recordmanager can destroy
the zaak at the right moment. The spec follows the story's ACs strictly, except the 'YYYYMMDD' notation.

## What Changes

- A new form.io ZAC extension `ZAC_brondatum`: a date field whose label, minimum date and showing ZAC sets itself:
  - Resultaattype chosen in the same form: the attribute `ZAC_TOON_BRONDATUM` names that field (`"ZK_Result"`). ZAC
    shows the brondatum field only while the chosen resultaattype has afleidingswijze 'Eigenschap', and the label
    follows the choice. A hidden field sends no brondatum.
  - Resultaattype fixed in the process: the attribute `ZAC_RESULTAATTYPE` holds a fixed omschrijving
    (`"Opgelegd - Eigenschap"`) or a value from the zaakdata (`"{{ zaak.zaakdata.ZK_Result }}"`). It gives the label;
    ZAC does not show or hide the field then.
  - Label: the 'Definitie' of the eigenschap that the resultaattype names as datumkenmerk, else 'Zaak archivering
    brondatum'.
  - The date picker offers no date before today.
  - ZAC uses form.io's documented JSON Logic conditional and Field Logic; the gemeente writes no validation, logic or
    JavaScript.
  - Showing and hiding is an addition: the backend still ignores a brondatum for another afleidingswijze and logs a
    warning (see below).
- Errors are shown as an error dialog that the backend triggers when the user completes the task, not as form.io
  validation:
  - a brondatum before the einddatum: the existing message "De brondatum kan niet voor de einddatum van de zaak
    liggen.";
  - a brondatum value that is not a date: a new error code and message "De brondatum is geen geldige datum.", instead
    of the current technical failure of the service task.
- The brondatum keeps the ISO notation (`yyyy-MM-dd`, or an ISO date-time as form.io stores it), as the CMMN REST API
  uses. 'YYYYMMDD' is only how Open Zaak stores the eigenschap; the story's 'YYYYMMDD' is a technical detail that
  ZAC already handles (team decision 2026-12-04).
- When `UpdateZaakJavaDelegate` gets a brondatum and the afleidingswijze of the resultaattype is not 'Eigenschap',
  it logs a warning (typed `LogEvent`) and still closes the zaak without the brondatum. CMMN is not changed.
- The BPMN guide documents `ZAC_brondatum`; the inrichtingsdocumentatie describes afleidingswijze 'Eigenschap' for a
  procestermijn with a variable period; the BPMN guide shows the story's 'Aanvraag Gebiedsverbod' as an example
  snippet with a brondatum field.

## Capabilities

### New Capabilities

- `formio-brondatum-field`: the `ZAC_brondatum` form.io extension: resultaattype source, label, showing and hiding,
  and minimum date.

### Modified Capabilities

- `zaak-brondatum`: a malformed brondatum from a BPMN process is refused with its own validation message; a brondatum
  for another afleidingswijze from a BPMN process is ignored *with a logged warning*; the BPMN user sees a refusal as
  an error dialog.

## Impact

- Backend: `UpdateZaakJavaDelegate` (invalid value → `InputValidationFailedException`, warning), `ErrorCode` (new
  code), the existing log event `BrondatumAfleidingswijzeNotSupported`. No new REST endpoint: the frontend reuses `GET /rest/zaken/resultaattypes/{zaaktypeUUID}`,
  which already returns `isDatumKenmerkVerplicht` and `datumKenmerkOmschrijving`.
- Frontend: `formio-setup-service.ts` (new `ZAC_brondatum` type), i18n (`nl.json`, `en.json`).
- Docs: `docs/manuals/bpmn-guide/` (guide with example snippets), `docs/manuals/inrichting-zaakafhandelcomponent/`.
- Tests: unit (delegate, form.io setup service spec), itest for the invalid value.
- No change to CMMN, the policy, the database, Solr, configuration or REST payloads; `scripts/test-data/` does not
  use this path. No ADR: this follows the existing ZAC extension pattern.
- Pull requests: PR 1 these specs (PZ-13616), PR 2 the full implementation, PR 3 the archive of the specs.
