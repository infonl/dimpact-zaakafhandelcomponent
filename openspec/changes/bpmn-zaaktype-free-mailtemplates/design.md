# Design

## Context

See proposal.md for the motivation. The current state:

- **Storage is a link table.** `ZaaktypeMailtemplateParameters` (table `zaaktype_mailtemplate_parameters`) links a
  zaaktype configuration to a `MailTemplate`. It has no column for a mail kind and no unique constraint on the kind.
  Its `equals` compares the template id.
- **One per kind is enforced in two places only.** The frontend (`mail-form.ts`) builds one control per kind from
  `getBeschikbareMailtemplateKoppelingen()`. `ZaaktypeConfiguration.setMailtemplateKoppelingen` merges with the key
  `it.mailTemplate?.mail`, so a second template of the same kind replaces the first.
- **The REST contract carries a list already.** `RestZaaktypeConfiguration.mailtemplateKoppelingen` is a
  `List<RestMailtemplateKoppeling>`, each with a `RestMailtemplate`.
- **The delete rule exists.** `MailTemplateService.delete` refuses a template that a zaaktype configuration links
  (`ERROR_CODE_MAIL_TEMPLATE_IS_IN_USE_BY_ZAAKTYPE_CONFIGURATION`), and the mail template admin page disables the
  delete button and lists the zaaktypes. The requirement is in the capability `systeemmailtemplates`.
- **The mail dialog has no template choice.** `mail-create.component.ts` loads
  `GET /rest/mailtemplates/ZAAK_ALGEMEEN/{zaakUUID}`: the first linked template of that kind, or else the system
  template. `RestZaak.isProcesGestuurd` tells the frontend that a zaak is BPMN.
- **The delegate chooses by name.** `SendEmailDelegate` reads its `template` field and calls
  `MailTemplateService.findMailtemplateByName`, over all mail templates.

## Goals / Non-Goals

**Goals:**
- A free list of shared mail templates for a BPMN zaaktype, stored without a schema change.
- A template dropdown in the 'E-mail versturen' dialog of a BPMN zaak.
- No change for a CMMN zaaktype or a CMMN zaak.

**Non-Goals:**
- A template choice in the 'Bevestiging sturen' dialog or in task forms.
- A change to `SendEmailDelegate` or `SendConfirmationEmailDelegate`. The delegate is not limited to the templates of
  the zaaktype, because existing process definitions name templates that no zaaktype lists.
- A dropdown for CMMN zaken, and a free list for CMMN zaaktypes.
- A new REST model or a database migration.
- A change to the zaakafzenders or the automatic confirmation of receipt of #8216.

## Decisions

### D1: The free list is stored as the existing koppelingen

The list of a BPMN zaaktype is `mailtemplateKoppelingen`, with one entry per template. The frontend sends the list
in the same payload field as today.

Alternative considered: a new entity and REST field for "templates of a BPMN zaaktype". Rejected: it is the same
relation (configuration ↔ template), it would need a migration and a second delete rule, and the mail template admin
page would need a second source for "in use by".

### D2: The backend merges koppelingen by template, not by mail kind

`setMailtemplateKoppelingen` merges with the key `it.mailTemplate?.id`, after it removed the entries that name a
template a second time, because the merge refuses duplicate keys. Two templates of the same kind are then both kept,
and a template that the payload names twice is stored once. For CMMN the frontend keeps sending at most one
template per kind, so the stored result is the same as before.

Alternative considered: keep the kind as key for CMMN and use the id for BPMN. Rejected: the entity would need to
know the engine, for no difference in the stored result.

### D3: The mail step has two template cards, chosen by the engine

`parameters-step-mail` shows the accordion per mail kind for CMMN and a new list card for BPMN. `MailForm` gets a
`mailtemplates: FormArray<FormControl<RestMailtemplate>>` next to the existing `mailtemplateKoppelingen` record.
`applyProcessDefinition` enables `mailtemplateKoppelingen` for CMMN and `mailtemplates` for BPMN, in the same way as
it enables `intakeMail` and `afrondenMail`. `toMailtemplateKoppelingen` returns the record when it is enabled, and
else the list, so that a configuration without a process definition keeps every stored koppeling.
`createMailForm` fills `mailtemplates` with every stored koppeling, so the koppelingen that a beheerder stored for a
BPMN zaaktype since #8216 appear as list entries.

The list card is a table (name, mail kind, remove button) with an add button, like the zaakafzenders card. The add
button opens a menu with the templates of `GET /rest/beheer/mailtemplates/koppelbaar` that are not in the list yet. That read is the one the accordion uses. It leaves out the signalering templates, whose variables have no
meaning in a mail of a behandelaar. The list may be empty: a required template would block the save of every
existing BPMN configuration, as the required default zaakafzender of #8216 did.

Alternative considered: a multi-select. Rejected: a table shows the mail kind of each template and matches the
zaakafzenders card.

### D4: A new read returns the mail templates of the zaaktype of a zaak

`GET /rest/mailtemplates?zaakUUID={uuid}` in `MailtemplateRestService` returns the `RestMailtemplate`s of the
koppelingen of the configuration of the zaak's zaaktype, ordered by `mailTemplateNaam`. It asserts
`policyService.readZaakRechten(zaak, loggedInUser).canLezen`. A query parameter is used because the path
`{mailtemplateEnum}/{zaakUUID}` already takes two path segments.

The existing `findMailtemplate` gets the same order before `firstOrNull { it.mail == mail }`, so its result is
stable when a list has several templates of one kind.

The frontend adds the read to `mailtemplate.service.ts`, to `read-policy.ts` (events `MAIL_TEMPLATES`, and the
zaaktype configuration event that the existing read of this resource uses) and to the invalidation maps next to
`/rest/mailtemplates/{mailtemplateEnum}/{zaakUUID}`.

Alternative considered: put the templates in `RestZaak`. Rejected: every zaak read would carry the template bodies.

### D5: The dialog shows the dropdown for a BPMN zaak with templates

`mail-create.component` runs the D4 query only when `zaak().isProcesGestuurd`. It shows an optional `zac-select`
"Mailtemplate" above the subject when the query has data with at least one template. The select is bound to a form
control `mailtemplate` that the send request leaves out. The start value of the dialog
stays the result of `findMailtemplate("ZAAK_ALGEMEEN", zaakUUID)`. When that template is in the list, the dropdown
shows it as chosen. A choice patches `onderwerp` and `body` and sets `variabelen`. The dialog does not ask for
confirmation before it replaces text that the behandelaar typed, as the task forms with a template do not either.
The send request does not change: it carries the subject and body, not a template id.

### D6: The delete rule needs no code change

A template in a free list is a koppeling, so `MailTemplateService.delete` refuses it and the admin page disables its
delete button. This change adds a test with a BPMN configuration that has two templates of one kind.

### D7: Two code layers are not needed

The change touches no Java code, so there is no conversion pull request. Backend and frontend go in one pull request.

## Risks / Trade-offs

- [A CMMN save through the API with two templates of one kind stores both, where the merge by kind kept one] → The
  admin screen cannot send this. `findMailtemplate` takes the first by name, so its result is stable;
  `PlanItemsRestService` takes the first it finds, as before. No validation is added, to keep the change small.
- [A beheerder rebinds a zaaktype from BPMN to CMMN with several templates of one kind] → The CMMN form shows the
  first by name per kind and the save drops the others. This is the behaviour of a change of process definition for
  other settings too.
- [A mail template that only a process definition names, through `SendEmailDelegate`, can still be deleted] → The
  BPMN guide advises to add such a template to the list of the zaaktype, which protects it.
- [A template in a list has a task kind, and its task variables stay unresolved in a zaak mail] → The list table
  shows the mail kind, and the dialog shows the text before sending.
- [The open change `unify-zaaktype-configuration-frontend` still describes koppelingen for every process definition]
  → Update its requirement "The mail step shows the settings that the process definition has use for" when this
  change is archived, if it is still open.

## Migration Plan

No data migration. Rollback is a revert of the pull request: a BPMN configuration with several templates of one kind
then shows the first per kind in the accordion, and keeps the others until the next save.

## Open Questions

- Which Jira story carries the pull requests: a reopened PZ-12975 or a new follow-up story. This changes the branch
  name and the PR footer only.
