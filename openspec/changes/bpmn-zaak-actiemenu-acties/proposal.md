## Why

A behandelaar of a zaak with a BPMN process cannot use 'Bevestiging versturen', 'E-mail versturen' and 'Besluit
vastleggen' from the action menu, while a behandelaar of a CMMN zaak can (PZ-12569). The zaak menu builder hides them
on purpose with `!zaak.isProcesGestuurd`. Since PZ-12975 (#8216) a beheerder sets the zaakafzenders, the mailtemplate
koppelingen and the automatic confirmation of a BPMN zaaktype in ZAPS, so these actions can now work for BPMN zaken.

## What Changes

- The action menu of a BPMN zaak shows 'Bevestiging versturen' under the same conditions as for a CMMN zaak. The
  action disappears once the confirmation of receipt was sent, by this action or automatically by ZAC.
- The action menu of a BPMN zaak shows 'E-mail versturen' under the same conditions as for a CMMN zaak.
- The mail dialog of a BPMN zaak is the CMMN dialog plus an optional 'Sjabloon' choice that offers the mailtemplates
  that ZAPS links to the zaaktype for the zaak mail kinds, not for the task mail kinds. Choosing a template fills the
  subject and the body. The mail dialog of a CMMN zaak stays unchanged.
- The action menu of a BPMN zaak shows 'Besluit vastleggen' under the same conditions as for a CMMN zaak: the zaaktype
  has a besluittype and the zaak is not in its intake phase.

## Capabilities

### New Capabilities

- `zaak-actiemenu`: which mail and besluit actions the action menu of a zaak offers for both engines, and the template
  choice in the mail dialog of a BPMN zaak.

### Modified Capabilities

None.

## Impact

- Frontend: `zaken/zaak-view/utils/zaak-view-menu.builder.ts` and its specs (`zaak-view-menu.builder.spec.ts`,
  `zaak-view.component.menu.spec.ts`), `mail/mail-create/` (template choice) and `nl.json`/`en.json` (label of the
  template choice).
- Backend: no change.
- API: no change. The template choice uses `RestZaak.zaaktype.zaakafhandelparameters.mailtemplateKoppelingen`, which
  ZAC already sends with every zaak. The test data scripts in `scripts/test-data/` stay as they are.
- Out of scope: letting a beheerder switch these actions on or off per zaaktype (the 'restitem' of the story, a later
  substory), the other differences in the table of the story (opschorten, verlengen, afhandelen), recording a confirmation
  that a BPMN process sends itself with `SendConfirmationEmailDelegate`, and recording the ZAPS confirmation for a BPMN
  process that ends during its start (tested at the end, else a separate bug).
