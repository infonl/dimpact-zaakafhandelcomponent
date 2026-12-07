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
does not make it required. The CMMN dialog also hides the field for other afleidingswijzen. The story's ACs ask to
ignore and log such a brondatum; on top of that, the team decided (2026-12-07, after a spike) that a BPMN form can
let ZAC show the field only for a chosen resultaattype with 'Eigenschap', with the attribute `ZAC_TOON_BRONDATUM`.
The CMMN REST API takes the brondatum as an ISO string (`toValidatedLocalDate()`); `yyyyMMdd` is only the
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
| BPMN: 'Eigenschap' tested and described in inrichtingsdocumentatie | tasks 3 and 4 |
| BPMN: only a date on/after the einddatum can be chosen | `formio-brondatum-field` minimum date + backend guard |
| BPMN: label = definitie, else 'Zaak archivering brondatum' | `formio-brondatum-field` label requirement |
| Achtergrond: positief → einddatum + periode + bewaartermijn; negatief → einddatum + bewaartermijn | existing `zaak-brondatum` requirements; example process |
| Testscenario 'Opgelegd - Hoofdzaak' | Works already; out of scope |
| (No AC) Show the field only for a chosen resultaattype with 'Eigenschap' | `formio-brondatum-field` show/hide requirement; team decision 2026-12-07 |

## Goals / Non-Goals

**Goals:**

- A gemeente adds a brondatum field to a BPMN task form with one `ZAC_TYPE` and one attribute, without validation,
  logic or JavaScript of its own.
- Every brondatum error reaches the user as a readable error dialog; task and zaak stay open.
- A brondatum that the delegate ignores leaves a warning in the log.

**Non-Goals:**

- No 'YYYYMMDD' input notation.
- No form.io validation messages at the field.
- No showing or hiding by ZAC for a fixed resultaattype (`ZAC_RESULTAATTYPE`): the resultaat is known when the
  process is designed, so the gemeente decides there.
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

4. **One attribute per situation**, mirroring `resultaattypeOmschrijving` of the delegate (a fixed value or a
   variable):
   - chosen in the same form → `ZAC_TOON_BRONDATUM` with the key of that field (`"ZK_Result"`): label and
     showing follow the choice;
   - fixed omschrijving → `ZAC_RESULTAATTYPE`, resolved at setup;
   - `{{ zaak.zaakdata.<key> }}` → `ZAC_RESULTAATTYPE`, resolved at setup from `RestZaak.zaakdata`, then treated as
     fixed. `FormioSetupService.createFormioForm` only gets the taak today; `taak-view.component.ts` already holds the
     zaak (it passes it to `zac-formio-wrapper` for the template context), so it also passes the zaak to the setup.
   *Alternative:* `ZAC_RESULTAATTYPE` with `{{ data.<key> }}` for the chosen case plus a separate show attribute —
   rejected: two attributes with the same field name for one field.

5. **Label and showing through form.io's documented logic, built by ZAC at setup.** The setup service reads the
   resultaattypes with `ZakenService.listResultaattypes` (the shared `ZacQueryClient` query, so the cache is shared
   with the `ZAC_resultaat` field) and writes on the component:
   - `ZAC_TOON_BRONDATUM`: `conditional.json` with the JSON Logic `{"in": [{"var": "data.<key>"}, [<names of the
     resultaattypes with isDatumKenmerkVerplicht>]]}`, and `logic` entries with a `json` trigger
     `{"==": [{"var": "data.<key>"}, "<naam>"]}` per such resultaattype and a `property` action that sets `label`
     to its `datumKenmerkOmschrijving`; the default label is the fallback. form.io's default `clearOnHide` removes
     the value of the hidden field, so no brondatum is sent.
   - `ZAC_RESULTAATTYPE`: `label` set directly to the `datumKenmerkOmschrijving` of that resultaattype when
     `isDatumKenmerkVerplicht`, else the fallback; no `conditional`, so a show/hide rule of the gemeente stays.
   `conditional.json` and Field Logic (`logic`) are documented in the form.io Components JSON Schema and Field Logic
   Schema; JSON Logic objects add no JavaScript string, in line with `formio-javascript-guidance`. A spike on the
   local stack (BPMN test zaaktype 6) confirmed: hidden without a choice, shown with the definitie as label for
   'Opgelegd - Eigenschap', hidden for 'Niet opgelegd', and an emptied value after hiding.

6. **Minimum date set by ZAC** on the datetime component (`datePicker.minDate`) to today. form.io builds the calendar
   widget from it (`DateTime.js`) and its rule `validateMinimumDate` refuses a typed date before it.

7. **Example = the story's 'Aanvraag Gebiedsverbod'**, extended with a `ZAC_brondatum` field (fixed
   `ZAC_RESULTAATTYPE` "Opgelegd - Eigenschap") and `brondatum` on the service task 'Verleend - Eigenschap', in
   `docs/manuals/bpmn-guide/examples/`. The guide shows the variant with `ZAC_resultaat` and `ZAC_TOON_BRONDATUM` as
   a JSON fragment.

## Risks / Trade-offs

- [`conditional.json` replaces a show/hide rule the gemeente put on a field with `ZAC_TOON_BRONDATUM`] → documented
  in the BPMN guide; with a chosen resultaattype the resultaattype decides.
- [A behandelaar fills in a brondatum for a resultaattype without 'Eigenschap' in a form without
  `ZAC_TOON_BRONDATUM`] → ignored and logged as the AC asks; the fallback label is shown in that case.
- [Lookup by omschrijving breaks when two resultaattypes share one] → same limitation as `getResultaatType(zaaktype,
  omschrijving)` in the delegate; acceptable.
- [#8203 behaviour change: an unsupported value type now gives 400 instead of a failing service task] → task and zaak
  still stay open; the BPMN guide is updated.
- [The story's AC still says 'YYYYMMDD'] → the decision is recorded here and in the proposal.

## Migration Plan

No data migration. Existing forms keep working; `ZAC_brondatum` is opt-in. Rollback is a code revert.

Pull requests: PR 1 this OpenSpec change (subtask PZ-13616); PR 2 the implementation (subtask PZ-13610); the last PR
the BPMN guide, the inrichtingsdocumentatie and the example (subtasks PZ-13612 and PZ-13611) together with the archive
of this change. The number of files of PR 2 is reported before the PR is made.
