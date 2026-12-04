# Proposal

## Why

A beheerder cannot set the mail settings of a BPMN zaaktype in the zaaktype configuration (ZAPS). The admin
screen hides the mail step for BPMN since #7608, which kept it closed "until it is released" for PZ-12975. Without
zaakafzenders and mailtemplates, behandelaren of a BPMN zaak cannot use the 'E-mail versturen' action that PZ-12569
adds. ZAC also sends the automatic confirmation of receipt for a productaanvraag only for a CMMN zaak. A beheerder
of a BPMN zaaktype therefore cannot switch it on.

## What Changes

- The admin screen shows the mail step for a zaaktype that is bound to a BPMN process definition. In that step the
  beheerder sets one or more zaakafzenders (with one default), one or more mailtemplate koppelingen, and the
  automatic confirmation of receipt (toggle, template, sender, reply-to). The validation is the same as for CMMN.
- The intake and afronden mail options stay CMMN only, because they belong to the CMMN user event listeners
  `INTAKE_AFRONDEN` and `ZAAK_AFHANDELEN`.
- The collapsed "Het proces van dit zaaktype verstuurt zelf de ontvangstbevestiging" section for BPMN is removed,
  because the beheerder now sets the confirmation in the screen.
- When ZAC creates a zaak of a BPMN zaaktype from a productaanvraag and the configuration enables the automatic
  confirmation, ZAC sends it after it starts the process. It sends it in the same way as for a CMMN zaak, and it
  records that the confirmation was sent. This replaces the rule that the confirmation is CMMN only.
- BPMN process definitions that send the confirmation themselves with `SendConfirmationEmailDelegate` keep working
  unchanged.
- No REST contract, database or BPMN delegate change: the backend already stores the mail settings of both
  engines.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `zaaktype-process-binding`: the requirement "The automatic confirmation of receipt is CMMN only" becomes "ZAC
  sends the automatic confirmation of receipt for both engines": ZAC also sends the confirmation for a BPMN zaak
  when the configuration enables it.
- `zaaktype-configuration`: a new requirement says that a beheerder can set the mail settings of a BPMN zaaktype
  in the admin screen, with the same validation as for CMMN.

## Impact

- Frontend: `src/main/app/src/app/admin/parameters-edit/zaaktype-configuration-form.ts` (`applyProcessDefinition`),
  the mail step component `steps/parameters-step-mail/` and its specs, `parameters-edit.component.spec.ts` (BPMN
  step list), and the `gegevens.mail.ontvangstbevestiging.door-proces` i18n key in `nl.json`/`en.json`.
- Backend: `ProductaanvraagBpmnService` calls `ProductaanvraagEmailService`. Unit tests and an integration test
  for a productaanvraag of a BPMN zaaktype.
- Docs: `docs/solution-architecture/productRequestSupport.md` (the BPMN flow now sends the confirmation too) and
  the BPMN guide in `docs/manuals/bpmn-guide/` (explains when to use the ZAPS toggle and when to use
  `SendConfirmationEmailDelegate`).
- Behaviour for existing BPMN configurations: one whose stored confirmation parameters are enabled starts to
  receive the confirmation from ZAC (see design.md, Risks).
- Follow-up, not in this change: the 'E-mail versturen' and 'Bevestiging versturen' actions for BPMN zaken
  (PZ-12569).
