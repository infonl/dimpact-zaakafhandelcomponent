# Spec Delta

## MODIFIED Requirements

### Requirement: A beheerder sets the mail settings of a BPMN zaaktype

The admin screen SHALL show the mail step for a zaaktype configuration that is bound to a BPMN process definition.
In that step the beheerder SHALL be able to set the zaakafzenders, a list of mail templates, and the automatic
confirmation of receipt with its template, sender and reply-to. The beheerder SHALL add the mail templates of the
list from the shared mail templates of the mail template admin page, and SHALL be able to remove them from the
list. The list SHALL NOT be tied to steps or mail kinds, and MAY be empty. The screen SHALL NOT show the mailtemplate
koppelingen per mail kind, nor the intake and afronden mail options, for a BPMN process definition, because they
belong to CMMN.

#### Scenario: BPMN zaaktype shows the mail step
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder opens its configuration
- **THEN** the screen shows the process model, general, mail, zaak beëindiging and koppelingen steps
- **AND** the mail step shows the zaakafzenders, the list of mail templates and the automatic confirmation of
  receipt, and no mailtemplate koppelingen per mail kind and no intake or afronden mail options

#### Scenario: Mail settings of a BPMN zaaktype are stored
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder adds two zaakafzenders, of which one is the default, adds two mail templates to the list,
  enables the automatic confirmation with a template and a sender, and saves
- **THEN** the stored configuration has these zaakafzenders, these two mail templates and these confirmation email
  parameters, and the screen shows them when the beheerder opens the configuration again

#### Scenario: The beheerder adds a shared mail template to the list
- **GIVEN** the mail template admin page has the mail templates "Uitnodiging gesprek" and "Besluit verzonden", and
  the list of a BPMN zaaktype has "Uitnodiging gesprek"
- **WHEN** the beheerder opens the control to add a mail template
- **THEN** it offers "Besluit verzonden" and not "Uitnodiging gesprek"

#### Scenario: One mail template is part of two zaaktypes
- **GIVEN** the list of BPMN zaaktype A has the mail template "Uitnodiging gesprek"
- **WHEN** the beheerder adds "Uitnodiging gesprek" to the list of BPMN zaaktype B and saves
- **THEN** both configurations have "Uitnodiging gesprek"

#### Scenario: The beheerder removes a mail template from the list
- **GIVEN** the list of a BPMN zaaktype has the mail templates "Uitnodiging gesprek" and "Besluit verzonden"
- **WHEN** the beheerder removes "Besluit verzonden" from the list and saves
- **THEN** the stored configuration has only "Uitnodiging gesprek", and the mail template "Besluit verzonden" still
  exists on the mail template admin page

#### Scenario: A CMMN zaaktype keeps the koppelingen per mail kind
- **GIVEN** a zaaktype whose configuration is bound to a CMMN case definition
- **WHEN** a beheerder opens its mail step
- **THEN** the step shows one mail template choice for each mail kind, as before this change, and no free list

## ADDED Requirements

### Requirement: The mail template list of a zaaktype keeps templates of the same mail kind

ZAC SHALL store every mail template in the list of a zaaktype configuration, also when several templates have the
same mail kind. ZAC SHALL store a mail template at most once in the list of one zaaktype configuration.

#### Scenario: Two templates of the same kind are both stored
- **GIVEN** two mail templates "Uitnodiging gesprek" and "Herinnering gesprek" that both have the kind "zaak algemeen"
- **WHEN** a beheerder saves the configuration of a BPMN zaaktype with both templates in its list
- **THEN** the stored configuration has both templates

#### Scenario: A template in the list twice is stored once
- **GIVEN** a save of a zaaktype configuration whose list names the mail template "Uitnodiging gesprek" twice
- **WHEN** ZAC stores the configuration
- **THEN** the stored configuration has "Uitnodiging gesprek" once
