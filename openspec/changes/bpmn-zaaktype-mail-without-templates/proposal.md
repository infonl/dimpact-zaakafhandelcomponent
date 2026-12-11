# Proposal

## Why

#8216 reopened the mail step of the zaaktype configuration for a BPMN zaaktype, with the zaakafzenders, the
mailtemplate koppelingen per mail kind and the automatic confirmation of receipt. The mailtemplate koppelingen link
one template to each of the fixed mail kinds (`ZAAK_ONTVANKELIJK`, `TAAK_AANVULLENDE_INFORMATIE`, ...), which are the
steps of the CMMN model. A BPMN process does not have these steps, so a beheerder of a BPMN zaaktype sets
koppelingen that have no meaning for the process.

A first follow-up replaced the koppelingen for BPMN with a free list of mail templates that a behandelaar can choose
from in the 'E-mail versturen' dialog. The team decided on 2026-12-10 not to do this in PZ-12975: a BPMN zaaktype
only needs the zaakafzenders and the automatic confirmation of receipt. Suggested mail templates for the mail dialog
are useful for BPMN and CMMN alike, and become a feature of their own in story PZ-13755.

## What Changes

- The mail step of a BPMN zaaktype shows the zaakafzenders and the automatic confirmation of receipt (toggle,
  template, sender, reply-to), and no mailtemplate koppelingen.
- When a beheerder saves the configuration of a BPMN zaaktype, ZAC stores it without mailtemplate koppelingen. A
  koppeling that a beheerder stored for a BPMN zaaktype since #8216 is removed with that save, so that a koppeling
  that the screen does not show never keeps a mail template from being deleted.
- A CMMN zaaktype keeps the mailtemplate koppelingen per mail kind.
- No REST contract, database or backend change. The 'E-mail versturen' dialog does not change.
- `SendEmailDelegate` and `SendConfirmationEmailDelegate` keep choosing a template by name from the shared mail
  templates.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `zaaktype-configuration`: the requirement "A beheerder sets the mail settings of a BPMN zaaktype" changes: the
  mail step of a BPMN zaaktype no longer has the mailtemplate koppelingen.

## Impact

- Frontend: `admin/parameters-edit/zaaktype-configuration-form.ts` (`applyProcessDefinition`),
  `steps/parameters-step-mail/` (component, template, `mail-form.ts`) and their specs.
- Existing data: a BPMN configuration with koppelingen keeps them until a beheerder saves it. Until then ZAC still
  proposes the linked template in the 'E-mail versturen' dialog of a zaak of that zaaktype.
- Not in this change: mail templates that a beheerder suggests for a zaaktype, and that a behandelaar chooses from
  when they send a mail from a zaak, for BPMN and CMMN. This is story PZ-13755.
