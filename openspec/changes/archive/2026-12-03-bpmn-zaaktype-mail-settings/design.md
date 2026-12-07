# Design

## Context

See proposal.md for the motivation. The current state:

- **Storage is already engine-agnostic.** `RestZaaktypeConfigurationConverter.toZaaktypeConfiguration` stores the
  zaakafzenders, the mailtemplate koppelingen and the confirmation email parameters (`ZaaktypeEmailParameters`) for
  both engines, and both engines share one REST resource. #7608 made the frontend send the stored values on save
  with `getRawValue()`, so no stored value was lost while the step was hidden.
- **The frontend hides the step on purpose.** `applyProcessDefinition` in
  `admin/parameters-edit/zaaktype-configuration-form.ts` disables the whole `mail` group for BPMN (`[mail, isCmmn]`).
  It also disables `automaticEmailConfirmation` for BPMN, with the comment "A BPMN process sends the confirmation of
  receipt itself". `parameters-step-mail.component.html` shows a collapsed panel with
  `gegevens.mail.ontvangstbevestiging.door-proces` when that control is disabled. The PR text of #7608 already
  describes how to reopen the step: remove `[mail, isCmmn]` and add `gegevens.mail` back to the BPMN steps in the
  spec.
- **Sending is CMMN only.** `ProductaanvraagCmmnService` calls
  `ProductaanvraagEmailService.sendConfirmationOfReceiptEmailFromProductaanvraag` after it has started the case and
  marked the productaanvraag as done. `ProductaanvraagBpmnService` does not call it. The requirement "The automatic
  confirmation of receipt is CMMN only" in `zaaktype-process-binding` records this decision. A BPMN process can send
  a confirmation itself with `SendConfirmationEmailDelegate` (documented in `docs/manuals/bpmn-guide/README.md`).
- `ProductaanvraagEmailService` records a sent confirmation with
  `ZaakService.setOntvangstbevestigingVerstuurdIfNotHeropend`. That sets a process variable through
  `ZaakVariabelenService.setVariable`, which already supports BPMN process instances by business key.

## Goals / Non-Goals

**Goals:**
- A beheerder sets the zaakafzenders, the mailtemplate koppelingen and the automatic confirmation of a BPMN
  zaaktype in the same mail step as for CMMN.
- The confirmation toggle has an effect for BPMN: ZAC sends the confirmation, as it does for CMMN.

**Non-Goals:**
- The 'E-mail versturen' and 'Bevestiging versturen' actions in the action menu of a BPMN zaak, and the choice of a
  template in the mail dialog. That is PZ-12569.
- A new data model for "templates per zaaktype". The existing mailtemplate koppelingen already let a beheerder link
  one template per mail kind. PZ-12569 decides how the mail dialog offers them for BPMN.
- Changes to `SendConfirmationEmailDelegate` or to existing BPMN process definitions.
- A REST, database or OpenAPI change.

## Decisions

### D1: Reopen the existing mail step instead of building a BPMN-specific one

Remove the `[mail, isCmmn]` and `[mail.controls.automaticEmailConfirmation, isCmmn]` entries from
`applyProcessDefinition`, and keep the `intakeMail`/`afrondenMail` entries, which already depend on the CMMN user
event listeners. The step then shows the zaakafzenders, the koppelingen and the confirmation for every bound process
definition. Remove the `@else` branch with the `door-proces` panel in `parameters-step-mail.component.html`, and
remove the `gegevens.mail.ontvangstbevestiging.door-proces` key from `nl.json` and `en.json`. The branch can no
longer be reached once the control is enabled for every bound process definition.

Alternative considered: a separate BPMN mail step. Rejected, because the settings and the validation are the same,
and the admin screen was unified for both engines (#7476).

### D2: ZAC sends the confirmation for BPMN, after the process has started and the claim is done

In `ProductaanvraagBpmnService.createAndStartZaak`, call
`productaanvraagEmailService.sendConfirmationOfReceiptEmailFromProductaanvraag` after `zaakProcessService.start` and
`productaanvraagClaimRepository.markDone`. Use the initiator result that `setUpZaakFromProductaanvraag` already
returns (its `betrokkene` and `klantcontactContactDetails.contactDetails.emailAddress`), as the CMMN service does.

- After `start`, because recording "ontvangstbevestiging verstuurd" sets a variable on the process instance, which
  only exists from then on.
- After `markDone`, as for CMMN: a failure while sending does not make ZAC handle the productaanvraag again, so it
  cannot create a second zaak or start a second process (see `docs/solution-architecture/productRequestSupport.md`).

Alternative considered: keep the confirmation CMMN only and show the toggle as information only. Rejected, because
the acceptance criteria ask that the beheerder can choose to send the confirmation, and a toggle without effect
misleads. Alternative considered: send through a BPMN delegate that reads the ZAPS parameters. Rejected, because it
needs every process definition to change and duplicates `ProductaanvraagEmailService`.

### D3: The ZAPS toggle and `SendConfirmationEmailDelegate` exist side by side

ZAC does not detect if a process definition also contains a confirmation task. The BPMN guide says: use the ZAPS
toggle for a plain confirmation of receipt, and use `SendConfirmationEmailDelegate` only when the process needs to
control when or whether the confirmation is sent. Do not use both for the same zaaktype.

### D4: One code layer

The frontend change (D1) and the backend change (D2) are both small and belong together: the toggle needs the
sending to have an effect. Each change builds on its own, but a split would not make the review clearly easier. So
one pull request between the OpenSpec PR and the archive PR.

## Risks / Trade-offs

- [A stored BPMN configuration may already have an enabled confirmation, for example from #7477, which briefly
  showed the step, or from a CMMN version before a switch to BPMN. After the release, ZAC sends the confirmation
  for it, and a process with a confirmation task then sends two.] → Mention it in the release notes and the BPMN
  guide, so that beheerders check their BPMN zaaktypes with a confirmation task. No data migration: #7608
  deliberately kept the stored values, and turning them off silently would lose a choice that a beheerder made.
- [Existing BPMN configurations without a default zaakafzender cannot be saved until the beheerder chooses one.
  This is what #7608 avoided.] → This is the CMMN rule and the intended behaviour now that the step is released.
  The mail step shows the error, so the beheerder sees what to fix.
- [A short BPMN process can end before ZAC sends the confirmation. Then there is no process instance to record
  "ontvangstbevestiging verstuurd" on, and `setVariable` throws `CaseOrProcessNotFoundException`.] → The mail is
  already sent and the productaanvraag is already done, so ZAC does not create a second zaak. Cover the order in a
  unit test. Handling a process that has already ended is out of scope.
- [The open change `unify-zaaktype-configuration-frontend` contains an admin-screen requirement that the BPMN mail
  step shows only the "process sends it itself" text.] → This change supersedes that text. When that change is
  archived, update its requirement "The mail step shows the settings that the process definition has use for"
  so that it matches this change.

## Migration Plan

No data migration. Deploy as usual. A rollback hides the step again and stops sending for BPMN. The values that a
beheerder stored in the meantime stay in the database.

## Assumptions

- "Mailtemplates die niet gekoppeld zijn aan specifieke stappen maar zelf gedefinieerd kunnen worden" means the
  existing mailtemplate koppelingen (one template per mail kind, all kinds offered for BPMN too). The mail kinds are
  not tied to steps of the BPMN process. How a behandelaar picks one of them in the mail dialog belongs to
  PZ-12569.
- The same validation as for CMMN applies to BPMN: exactly one default zaakafzender, and a template and a sender
  when the confirmation is enabled.
- The intake and afronden mail options stay hidden for BPMN, because they are tied to CMMN user event listeners.
- The confirmation uses the same address resolution as for CMMN: the email address of the productaanvraag first,
  then the initiator's address from Open Klant.
- No itest asserts today that ZAC sends no confirmation for a BPMN productaanvraag. If one exists, it changes with
  this change.
- The item has no Figma design. The screen is the existing CMMN mail step, so no new design is needed.
