## Context

PZ-12615 (procestermijn 'bekend – variabele periode', e.g. a gebiedsverbod) builds on PR #8203 (PZ-12617), which
already:

- added the optional field `brondatum` to `UpdateZaakJavaDelegate` and the extension
  `Expression.resolveValueAsOptionalLocalDate` (accepts `LocalDate`, `java.util.Date`, ISO date, ISO date-time; null or
  blank means no brondatum; another type throws `IllegalArgumentException`, a malformed string
  `DateTimeParseException`);
- routes the brondatum through `ZgwApiService.closeZaak` → `processBrondatumProcedure`, which writes the eigenschap
  for afleidingswijze 'Eigenschap' and throws `InputValidationFailedException(ERROR_CODE_BRONDATUM_CANNOT_BE_BEFORE_END_DATE)`
  for a date before today; that reaches the client as 400 (`BpmnZaakBrondatumArchiveTest`);
- documented the field in the BPMN guide.

The CMMN reference: the 'Zaak afhandelen' dialog labels the brondatum field with `datumKenmerkOmschrijving` (the
definitie, resolved in `ZaakService.listResultTypes`) or 'Zaak archivering brondatum', blocks dates before today, and
does not make it required. The CMMN dialog also hides the field for other afleidingswijzen; the story's ACs do not
ask for that in BPMN (they ask to ignore and log), so this change does not hide the field. The CMMN REST API takes the brondatum as an ISO string (`toValidatedLocalDate()`); `yyyyMMdd` is only the
storage format of the eigenschap in Open Zaak. `GET /rest/zaken/resultaattypes/{zaaktypeUUID}` serves the resultaattypes
with these fields and is already used by the form.io `ZAC_resultaat` field.

The story's example process 'Aanvraag Gebiedsverbod' (form `beoordelenAanvraag`) has no `ZAC_resultaat` field: a
plain select `beoordeling` drives a gateway to one `UpdateZaakJavaDelegate` per resultaattype with a fixed
`resultaattypeOmschrijving`. So both a fixed and a chosen resultaattype must work.

Story-to-spec coverage:

| Story AC | Covered by |
|---|---|
| Optional field brondatum on `UpdateZaakJavaDelegate`, used for afleidingswijze 'Eigenschap' | Done in #8203; `zaak-brondatum` "A brondatum can be given…" |
| Format 'YYYYMMDD' | ISO notation, as the CMMN API (team decision 2026-12-04) |
| Definitie available to FormIO, else 'Zaak archivering brondatum' | `formio-brondatum-field` label requirement |
| Clear errors for wrong format or date before einddatum | `zaak-brondatum` "not a date" (new message) and "before the einddatum": error dialog |
| Other afleidingswijze: ignored and warning logged | `zaak-brondatum` "ignored with a warning" (delegate only) |
| BPMN: 'Eigenschap' tested and described in inrichtingsdocumentatie | tasks 4 and 5 |
| BPMN: only a date on/after the einddatum can be chosen | `formio-brondatum-field` minimum date + backend guard |
| BPMN: label = definitie, else 'Zaak archivering brondatum' | `formio-brondatum-field` label requirement |
| Achtergrond: positief → einddatum + periode + bewaartermijn; negatief → einddatum + bewaartermijn | existing `zaak-brondatum` requirements; example process |
| Testscenario 'Opgelegd - Hoofdzaak' | Works already; out of scope |

## Goals / Non-Goals

**Goals:**

- A gemeente adds a brondatum field to a BPMN task form with one `ZAC_TYPE` and one attribute, without validation,
  logic or JavaScript of its own.
- Every brondatum error reaches the user as a readable error dialog; task and zaak stay open.
- A brondatum that the delegate ignores leaves a warning in the log.

**Non-Goals:**

- No 'YYYYMMDD' input notation.
- No form.io validation messages at the field.
- No showing or hiding of the field by ZAC: the ACs ask to ignore a brondatum for another afleidingswijze and log a
  warning, not to hide the field.
- No `required` set by ZAC: the gemeente may tick 'required' in its form, as CMMN leaves the field optional.
- No change to CMMN (also no warning in the shared `processBrondatumProcedure`), to 'Brondatum zetten', or to other
  afleidingswijzen.

## Decisions

1. **ISO notation.** Same as the CMMN REST API and #8203. *Alternative:* 'YYYYMMDD' — rejected, it is the Open Zaak
   storage format that ZAC already converts to.

2. **Errors as backend exceptions in the existing error dialog.** `UpdateZaakJavaDelegate` catches the
   `DateTimeParseException`/`IllegalArgumentException` of `resolveValueAsOptionalLocalDate` and throws
   `InputValidationFailedException(ERROR_CODE_BRONDATUM_INVALID)` (`msg.error.brondatum.invalid`, "De brondatum is
   geen geldige datum.") before `closeZaak`. The task is completed with `completeTaakMutation`; the global mutation
   `onError` of the ZAC query client (`query-client.ts`) passes the 400 to `FoutAfhandelingService.foutAfhandelen`,
   which opens the plain error dialog for a 400 with a message, so no frontend change is needed for it.
   *Alternatives:* form.io validation in the form JSON (every gemeente writes it) and
   the generic CMMN message (says not what is wrong) — rejected.

3. **Warning in the delegate only.** The delegate already reads the resultaattype; when a brondatum is given and
   `brondatumArchiefprocedure.afleidingswijze` is not `EIGENSCHAP`, it logs `BrondatumAfleidingswijzeNotSupported` at
   warning level. CMMN keeps its behaviour.

4. **`ZAC_RESULTAATTYPE` with a fixed value or a variable**, mirroring `resultaattypeOmschrijving` of the delegate:
   - fixed omschrijving → resolved at setup;
   - `{{ zaak.zaakdata.<key> }}` → resolved at setup from `RestZaak.zaakdata`, then treated as fixed.
     `FormioSetupService.createFormioForm` only gets the taak today; `taak-view.component.ts` already holds the zaak
     (it passes it to `zac-formio-wrapper` for the template context), so it also passes the zaak to the setup;
   - `{{ data.<key> }}` → dynamic, through form.io JSON Logic on `data.<key>`.
   *Alternative:* `refreshOn` to a `ZAC_resultaat` field only — rejected, the story's example process uses a fixed
   resultaattype.

5. **Label set by ZAC at setup; no show/hide.** The setup service reads the resultaattypes from the cached
   `/rest/zaken/resultaattypes/{zaaktypeUUID}` query (via `ZacQueryClient`) and sets the label:
   - fixed and zaakdata: `label` set directly to the `datumKenmerkOmschrijving` of that resultaattype when
     `isDatumKenmerkVerplicht`, else the fallback;
   - `{{ data.<key> }}`: `logic` entries with a JSON Logic trigger per resultaattype with a definitie and a
     *property* action that sets `label`; the default label is the fallback. form.io (`@formio/core`
     `Evaluator.evaluate`) evaluates an object as JSON Logic, so no JavaScript string is added, in line with
     `formio-javascript-guidance`.
   ZAC sets no `hidden`, `conditional` or `customConditional`, so a show/hide rule the gemeente put on the field is
   untouched.

6. **Minimum date set by ZAC** on the datetime component (`datePicker.minDate` / `widget.minDate`) to today.

7. **Example = the story's 'Aanvraag Gebiedsverbod'**, extended with a `ZAC_brondatum` field (fixed
   `ZAC_RESULTAATTYPE` "Opgelegd - Eigenschap") and `brondatum` on the service task 'Verleend - Eigenschap', in
   `docs/manuals/bpmn-guide/examples/`. The guide shows the dynamic variant with `ZAC_resultaat` as a JSON fragment.

## Risks / Trade-offs

- [form.io re-evaluates `logic` but does not redraw a changed label in time] → spike (task 2.1); fallback: redraw from
  the change handler.
- [A behandelaar fills in a brondatum for a resultaattype without 'Eigenschap'] → ignored and logged as the AC asks;
  the fallback label 'Zaak archivering brondatum' is shown in that case.
- [Lookup by omschrijving breaks when two resultaattypes share one] → same limitation as `getResultaatType(zaaktype,
  omschrijving)` in the delegate; acceptable.
- [#8203 behaviour change: an unsupported value type now gives 400 instead of a failing service task] → task and zaak
  still stay open; the BPMN guide is updated.
- [The story's AC still says 'YYYYMMDD'] → the decision is recorded here and in the proposal.

## Migration Plan

No data migration. Existing forms keep working; `ZAC_brondatum` is opt-in. Rollback is a code revert.

Pull requests: PR 1 this OpenSpec change (subtask PZ-13616); PR 2 the full implementation, docs and example; PR 3 the
archive of this change. The number of files of PR 2 is reported before the PR is made.
