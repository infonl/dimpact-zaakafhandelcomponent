# Proposal

## Why

PZ-12975 asks that a beheerder can record one or more mail templates for a BPMN zaaktype, and says: "de templates
zijn niet gekoppeld aan specifieke stappen maar kunnen zelf worden gedefinieerd". #8216 reopened the CMMN mail step
unchanged for BPMN. That step offers one template for each of seven fixed mail kinds (`ZAAK_ONTVANKELIJK`,
`TAAK_AANVULLENDE_INFORMATIE`, ...), which are the CMMN steps. A BPMN process does not have these steps, and nothing
lets a behandelaar of a BPMN zaak choose one of the zaaktype's templates when they send a mail. The templates part of
the story was therefore misread. The zaakafzenders and the automatic confirmation of receipt of #8216 are correct and
stay.

## What Changes

- In the mail step of a BPMN zaaktype, the accordion with one template per mail kind is replaced by a free list of
  mail templates. The beheerder adds and removes templates from the shared mail templates of the mail template admin
  page. A template can be part of many zaaktypes. The list has no link to steps or mail kinds, and it can hold
  several templates of the same kind.
- A CMMN zaaktype keeps the accordion with one template per mail kind.
- The 'E-mail versturen' dialog of a BPMN zaak gets a mail template dropdown with the templates of the zaaktype.
  When the behandelaar chooses a template, the dialog fills the subject and the body from it. The dialog of a CMMN
  zaak does not change.
- A new REST read returns the mail templates of the zaaktype of a zaak, for that dropdown.
- A mail template that is in the list of a zaaktype cannot be deleted. The capability `systeemmailtemplates` has
  this rule already for every template that a zaaktype configuration links (PZ-13417), so its requirement does not
  change. This change adds a test for a template in the list of a BPMN zaaktype.
- `SendEmailDelegate` keeps choosing a template by name from the shared mail templates. The BPMN guide explains both
  ways to choose a template, and advises to add a template that a process uses to the zaaktype's list, which
  protects it from deletion.
- No database change: the existing link table between a zaaktype configuration and a mail template stores the list.
  The REST contract of the zaaktype configuration stays the same.

## Capabilities

### New Capabilities

- `zaak-mail-template-choice`: a behandelaar who sends a mail from a zaak of a BPMN zaaktype chooses one of the mail
  templates that the beheerder put in the configuration of that zaaktype.

### Modified Capabilities

- `zaaktype-configuration`: the requirement "A beheerder sets the mail settings of a BPMN zaaktype" changes: the
  mail step of a BPMN zaaktype shows a free list of shared mail templates instead of the mailtemplate koppelingen
  per mail kind. A new requirement says that the stored list keeps several templates of the same mail kind.

## Impact

- Frontend: `admin/parameters-edit/steps/parameters-step-mail/` (component, template, `mail-form.ts`, specs),
  `admin/parameters-edit/zaaktype-configuration-form.ts`, `mail/mail-create/` (dropdown), `mailtemplate.service.ts`,
  the read policy and invalidation maps in `shared/http/`, and i18n keys in `nl.json`/`en.json`.
- Backend: `ZaaktypeConfiguration.setMailtemplateKoppelingen` (merge by template instead of by mail kind),
  `MailtemplateRestService` (new read, stable order), unit tests, and an integration test.
- OpenAPI spec and the generated frontend types: one new GET.
- Docs: `docs/manuals/bpmn-guide/README.md` (how a BPMN zaak chooses a mail template).
- Existing data: the koppelingen that a beheerder stored for a BPMN zaaktype since #8216 become the entries of its
  list. No migration.
- Jira: PZ-12975 has status Done. This change needs a reopened story or a follow-up story for its pull requests.
