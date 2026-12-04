## Why

A behandelaar of a zaak with a BPMN process cannot use 'Bevestiging versturen', 'E-mail versturen' and 'Besluit
vastleggen' from the action menu, while a behandelaar of a CMMN zaak can (PZ-12569). The zaak menu builder hides them
on purpose with `!zaak.isProcesGestuurd`. Since PZ-12975 (#8216) a beheerder sets the zaakafzenders, the mailtemplate
koppelingen and the automatic confirmation of a BPMN zaaktype in ZAPS, so these actions can now work for BPMN zaken.

There is also a gap in the confirmation of receipt that a BPMN process sends itself with `SendConfirmationEmailDelegate`:
ZAC does not record it, so 'Bevestiging versturen' would stay available after the confirmation was sent automatically.

## What Changes

- The action menu of a BPMN zaak shows 'Bevestiging versturen' under the same conditions as for a CMMN zaak. The
  action disappears once the confirmation of receipt was sent, by this action or automatically by ZAC.
- `SendConfirmationEmailDelegate` records on the zaak that the confirmation of receipt was sent, as ZAC already does
  when a behandelaar sends it and when ZAC sends it on creation from a productaanvraag.
- The action menu of a BPMN zaak shows 'E-mail versturen' under the same conditions as for a CMMN zaak.
- The mail dialog of a BPMN zaak is the CMMN dialog plus an optional 'Sjabloon' choice that offers the mailtemplates
  that ZAPS links to the zaaktype for the zaak mail kinds, not for the task mail kinds. Choosing a template fills the
  subject and the body. The mail dialog of a CMMN zaak stays unchanged.
- The action menu of a BPMN zaak shows 'Besluit vastleggen' under the same conditions as for a CMMN zaak: the zaaktype
  has a besluittype and the zaak is not in its intake phase.
- A BPMN zaak whose confirmation was sent automatically no longer shows the indicatie 'Ontvangstbevestiging niet
  verstuurd' after its process has ended.

## Capabilities

### New Capabilities

- `zaak-actiemenu`: which mail and besluit actions the action menu of a zaak offers for both engines, and the template
  choice in the mail dialog of a BPMN zaak.

### Modified Capabilities

- `zaaktype-process-binding`: the requirement "ZAC sends the automatic confirmation of receipt for both engines" now
  also says that ZAC records a confirmation that a BPMN process sends itself.

## Impact

- Frontend: `zaken/zaak-view/utils/zaak-view-menu.builder.ts` and its specs (`zaak-view-menu.builder.spec.ts`,
  `zaak-view.component.menu.spec.ts`), `mail/mail-create/` (template choice) and `nl.json`/`en.json` (label of the
  template choice).
- Backend: `flowable/bpmn/delegate/SendConfirmationEmailDelegate.kt` and its unit test and itest.
- API: no change. The template choice uses `RestZaak.zaaktype.zaakafhandelparameters.mailtemplateKoppelingen`, which
  ZAC already sends with every zaak. The test data scripts in `scripts/test-data/` stay as they are.
- Release notes: zaken whose process sent a confirmation before this release still show the indicatie once their
  process has ended; they are not repaired.
- Out of scope: letting a beheerder switch these actions on or off per zaaktype (the 'restitem' of the story, a later
  substory), the other differences in the table of the story (opschorten, verlengen, afhandelen), and recording the
  ZAPS confirmation for a BPMN process that ends during its start (tested at the end, else a separate bug).
