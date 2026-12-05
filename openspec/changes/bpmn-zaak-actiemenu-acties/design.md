## Context

See proposal.md for the motivation. The current state on `main`, after PZ-12975 (#8216):

- **The menu hides the actions on purpose.** In `zaken/zaak-view/utils/zaak-view-menu.builder.ts`, `zaakMenuItems`
  shows 'Bevestiging versturen' and 'E-mail versturen' only when `zaak.rechten.canBehandelen && !zaak.isProcesGestuurd`,
  and 'Besluit vastleggen' only when, among others, `!zaak.isProcesGestuurd`. All other conditions are engine-agnostic.
- **The backend already supports the actions for BPMN.** `zaak-rechten.rego` does not look at the engine for
  `versturen_email`, `versturen_ontvangstbevestiging` and `vastleggen_besluit`. `MailRestService` checks only these
  rights. `RestZaak.isOntvangstbevestigingVerstuurd` reads the `ontvangstbevestigingVerstuurd` variable of the case or
  process instance, and falls back to the historic process variables (`ZaakVariabelenService.findProcessVariables`).
- **ZAPS now holds the mail settings of a BPMN zaaktype.** The zaakafzenders feed the sender choice of both mail dialogs
  (`ZaakRestService.listAfzendersVoorZaak`), and the mailtemplate koppelingen feed `GET /rest/mailtemplates/{mail}/{zaak}`,
  which the dialogs use to fill the subject and the body. ZAC sends the ZAPS confirmation for a BPMN productaanvraag
  and records it (`ProductaanvraagBpmnService` → `ProductaanvraagEmailService` →
  `ZaakService.setOntvangstbevestigingVerstuurdIfNotHeropend`).
- **The koppelingen already reach the frontend.** `RestZaaktypeConverter.convert` fills
  `RestZaak.zaaktype.zaakafhandelparameters` with `inclusiefRelaties = true`, so every zaak carries
  `mailtemplateKoppelingen`, each with the whole `RestMailtemplate` (`mailTemplateNaam`, `onderwerp`, `body`, `mail`,
  `variabelen`).
- **A local start exists** (`stash@{0}`, branch `feature/PZ-13634-enable-action-menu-for-BPMN`): the
  `!zaak.isProcesGestuurd` conditions are removed from the menu builder, and `mail-create` has a required `sjablonen`
  select that it shows only for `zaak().isProcesGestuurd`, filled from `MailtemplateBeheerService.listMailtemplates()`.
  This design builds on that start.

## Goals / Non-Goals

**Goals:**
- 'Bevestiging versturen', 'E-mail versturen' and 'Besluit vastleggen' behave the same in the action menu of a BPMN
  zaak as in that of a CMMN zaak.
- A behandelaar of a BPMN zaak chooses one of the templates that ZAPS links to the zaaktype in the mail dialog.
- A confirmation that ZAC sends automatically from ZAPS makes 'Bevestiging versturen' disappear, as it already records
  it.

**Non-Goals:**
- Switching these actions on or off per zaaktype (the 'restitem' of the story).
- A template choice in the mail dialog of a CMMN zaak.
- The `ONTVANGSTBEVESTIGING_NIET_VERSTUURD` indicatie, which `RestZaakConverter` sets only for zaken without a running
  BPMN process.
- The other differences in the table of the story: opschorten, verlengen, afhandelen (PZ-9606).
- Recording a confirmation that a BPMN process sends itself with `SendConfirmationEmailDelegate`: the AC does not ask
  for it.
- Recording the ZAPS confirmation for a BPMN process that ends during `start` (see Risks).

## Decisions

### D1: Drop the engine check in the menu builder, keep every other condition

Remove `!zaak.isProcesGestuurd` from the two conditions in `zaakMenuItems`, as the local start does. The remaining
conditions (rights, `isOntvangstbevestigingVerstuurd`, `isOpen`, `isInIntakeFase`, `isBesluittypeAanwezig`) are the
CMMN conditions, which the AC asks for ("gelijk aan CMMN"). The intake condition stays because the
`vastleggen_besluit` policy refuses a besluit in the intake phase anyway. No backend or policy change is needed.

### D2: The template choice reads the koppelingen that come with the zaak

The options of the `sjablonen` select are `zaak().zaaktype.zaakafhandelparameters?.mailtemplateKoppelingen`, mapped to
their `mailtemplate`, kept only when `mailtemplate.mail` is `ZAAK_ALGEMEEN`, `ZAAK_ONTVANKELIJK`,
`ZAAK_NIET_ONTVANKELIJK` or `ZAAK_AFGEHANDELD`, and shown by `mailTemplateNaam`. No new endpoint and no extra request.
The task mail kinds (`TAAK_*`) are left out because their task variables cannot be filled outside a task.

Alternatives considered:
- `MailtemplateBeheerService.listMailtemplates()` from the local start. Rejected: `GET /rest/beheer/mailtemplates`
  asserts `canBeheren`, so a behandelaar gets 403, and it lists every template, not the ones "voorgedefinieerd in ZAPS"
  that the AC asks for.
- A new behandelaar endpoint that lists the koppelingen of a zaak. Rejected: the zaak already carries them.

### D3: The template choice is optional and BPMN only

Keep the select of the local start inside `@if (zaak().isProcesGestuurd)`, with the translated label `sjabloon`, but
without `Validators.required`, and disable the control for a CMMN zaak. The dialog keeps filling the subject and the
body from the `ZAAK_ALGEMEEN` template as for CMMN ("hetzelfde scherm als bij CMMN"). On a change of the control, patch
`onderwerp` and `body` with the chosen template and set `variabelen` to its variables, as `ngOnInit` does now. The send
request does not change: the template only fills the form.

Why not required: a required select needs a preselected value to stay "the same screen as CMMN", and a zaaktype
without koppelingen would then block every mail. Optional keeps the CMMN behaviour and adds the choice on top.

### D4: Three pull requests, as for PZ-12975

1. The OpenSpec PR on `feature/PZ-13634-enable-action-menu-for-BPMN-openspec`, from `main`.
2. The code PR on `feature/PZ-13634-enable-action-menu-for-BPMN`, based on the OpenSpec branch. The menu change and the
   dialog change are small, frontend only, and belong together.
3. The archive PR, based on the code branch.

## Risks / Trade-offs

- [The ZAPS confirmation of PZ-12975 cannot be recorded when the BPMN process ends during `start`, because the process
  has no wait state. The mail is sent, `setVariable` throws `CaseOrProcessNotFoundException` and
  `ProductaanvraagService` logs a WARNING. The zaak then counts as a zaak without a running process, so it shows the
  indicatie 'Ontvangstbevestiging niet verstuurd' and 'Bevestiging versturen'.] → Out of scope for this story. It is
  tested together at the end (task 4.3); when it happens, it becomes a separate task or bug.
- [A BPMN process that sends the confirmation itself with `SendConfirmationEmailDelegate` does not record it, so
  'Bevestiging versturen' stays in the menu after that confirmation.] → Out of scope: the AC names the confirmation
  that ZAC sends. A separate task can let the delegate record it.
- [A BPMN zaaktype with both the ZAPS confirmation and a confirmation task in its process sends two confirmations.] →
  Existing risk of PZ-12975; the BPMN guide advises to use one of them.
- [The local start changes `mail-create.component.ts` beyond the feature: it removes the `UtilService` field, adds
  stray whitespace and commented-out code, and keeps the `UtilService` import.] → Clean this up when applying.

## Migration Plan

No data migration. Deploy as usual. A rollback hides the actions for BPMN zaken again.
