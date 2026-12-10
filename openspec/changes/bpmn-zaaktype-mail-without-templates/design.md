# Design

## Context

`applyProcessDefinition` in `zaaktype-configuration-form.ts` enables the settings that the bound process definition
has use for and disables the others. The steps show only the enabled settings. Since #8216 it enables the whole mail
group for BPMN, and it disables the intake and afronden mail options because they belong to CMMN user event
listeners.

## Decisions

### D1: The mailtemplate koppelingen are a CMMN setting in the form

`applyProcessDefinition` enables `mail.controls.mailtemplateKoppelingen` only for a CMMN case definition, in the same
way as the intake and afronden mail options. The mail step shows the templates card only when that control is
enabled.

### D2: A BPMN configuration is stored without koppelingen

`toMailtemplateKoppelingen` returns an empty list when the mail group is in use and the koppelingen are not. The
backend replaces the stored koppelingen with the list it receives, so the save removes the koppelingen that a
beheerder stored for a BPMN zaaktype since #8216.

Alternative: keep the stored koppelingen and only hide them. Rejected, because a mail template that a zaaktype
configuration links cannot be deleted (capability `systeemmailtemplates`), and the beheerder would have no screen
to remove the link in.

A configuration without a process definition keeps its koppelingen as they were read: its mail group is disabled as
a whole, and the form carries the settings of the steps that the beheerder cannot open.

### D3: No backend rule

The backend keeps accepting koppelingen for every zaaktype configuration. The REST contract stays the same, and the
only writer of a BPMN configuration is the admin screen. A backend rule would also need a data migration for the
koppelingen stored since #8216.

## Risks

- A BPMN configuration that nobody saves keeps its koppelingen, and ZAC keeps proposing the linked template for a
  zaak of that zaaktype. The koppelingen exist only since #8216, on environments where a beheerder set them.
