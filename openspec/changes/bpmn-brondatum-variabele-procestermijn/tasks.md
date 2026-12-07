## 1. Backend: delegate errors and warning (PR 2)

- [x] 1.1 Add `ERROR_CODE_BRONDATUM_INVALID` (`msg.error.brondatum.invalid`) to `ErrorCode` and the translations in
  `nl.json` ("De brondatum is geen geldige datum.") and `en.json`
- [x] 1.2 `UpdateZaakJavaDelegate`: turn a `DateTimeParseException` or `IllegalArgumentException` from
  `resolveValueAsOptionalLocalDate` into `InputValidationFailedException(ERROR_CODE_BRONDATUM_INVALID)` before
  `closeZaak`
- [x] 1.3 `UpdateZaakJavaDelegate`: log `BrondatumAfleidingswijzeNotSupported` at warning level when a brondatum is
  given and the afleidingswijze of the resultaattype is not 'Eigenschap'; check the fields against
  `docs/development/logging.md`
- [x] 1.4 `UpdateZaakJavaDelegateTest`: `20270604`, `04-06-2027` and an unsupported type give the new error and do
  not close the zaak; warning for 'Afgehandeld' with a brondatum; no warning without or with an empty brondatum; no
  warning for 'Eigenschap'

## 2. Frontend: `ZAC_brondatum` form.io field (PR 2)

- [ ] 2.1 Confirm in the running form which property of the datetime component (`datePicker.minDate` or
  `widget.minDate`) blocks dates before today in @formio/js 5.7.2 (showing, hiding and the label were confirmed by the
  spike branch `spike/PZ-12615-brondatum-verbergen`)
- [x] 2.2 Add `BRONDATUM = "ZAC_brondatum"` to `KNOWN_ZAC_FIELDS` and `initializeBrondatumField` in
  `formio-setup-service.ts`, starting from the spike: read the resultaattypes with
  `ZakenService.listResultaattypes`; for `ZAC_TOON_BRONDATUM` set `conditional.json` and the label `logic`; for
  `ZAC_RESULTAATTYPE` (fixed, `{{ zaak.zaakdata.<key> }}`) set the label only; set the minimum date
- [x] 2.3 Spec tests for every scenario of `formio-brondatum-field` (new spec file
  `formio-setup-service.brondatum-field.spec.ts`, like the other field specs)
- [x] 2.4 Pass the zaak from `taak-view.component.ts` to `FormioSetupService.createFormioForm`, so that
  `{{ zaak.zaakdata.<key> }}` can be resolved; update the callers and their specs
- [ ] 2.5 Check manually that a 400 from completing a form.io task opens the error dialog with the translated
  message (global mutation `onError` → `FoutAfhandelingService`)

## 3. Integration tests (PR 2)

- [ ] 3.1 Add a `ZAC_brondatum` field to the itest form of `closeZaakWithBrondatum` (BPMN test zaaktype 6)
- [ ] 3.2 `BpmnZaakBrondatumArchiveTest`: a malformed brondatum gives 400 with `msg.error.brondatum.invalid`, the zaak
  stays open and no eigenschap is written

## 4. Documentation and example (last PR, together with the archive of this change; subtasks PZ-13612 and PZ-13611)

- [ ] 4.1 BPMN guide: add `ZAC_brondatum` to the ZAC extensions with `ZAC_TOON_BRONDATUM` (a JSON fragment with
  `ZAC_resultaat`, and the note that ZAC's show/hide rule replaces a rule of the gemeente on that field) and
  `ZAC_RESULTAATTYPE` (fixed and zaakdata); update the 'Brondatum' section (error dialog, warning for other
  afleidingswijzen)
- [ ] 4.2 Example: the story's 'Aanvraag Gebiedsverbod' (BPMN + form `beoordelenAanvraag`) with a `ZAC_brondatum`
  field and `brondatum` on 'Verleend - Eigenschap', in `docs/manuals/bpmn-guide/examples/` (subtask PZ-13611)
- [ ] 4.3 Inrichtingsdocumentatie, 'Afhandelwijze brondatum - Eigenschap': BPMN use for a procestermijn 'bekend –
  variabele periode', `Definitie` as label, link to the example (subtask PZ-13612)

## 5. Verification (PR 2)

- [ ] 5.1 `./gradlew spotlessApply detektApply detekt`, the unit tests, `npm run lint` / `npm run test` and
  `openspec validate bpmn-brondatum-variabele-procestermijn --strict` green
- [ ] 5.2 Run the affected itests locally
- [ ] 5.3 Manual test on the local stack with the example process: positief resultaat with a period, negatief
  resultaat, a date before today, a label with and without definitie, and the dynamic variant with `ZAC_resultaat`
- [ ] 5.4 Report the number of files of PR 2 before the PR is made
