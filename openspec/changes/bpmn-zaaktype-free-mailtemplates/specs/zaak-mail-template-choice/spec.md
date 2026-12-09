# Spec Delta

## Purpose

Lets a behandelaar who sends a mail from a zaak of a BPMN zaaktype start from one of the mail templates that the
beheerder put in the configuration of that zaaktype.

## ADDED Requirements

### Requirement: ZAC returns the mail templates of the zaaktype of a zaak

ZAC SHALL return, for a zaak, the mail templates in the configuration of its zaaktype, ordered by name. ZAC SHALL
return an empty list when the configuration has no mail templates. ZAC SHALL refuse the request of a user who is
not allowed to read the zaak.

#### Scenario: The templates of the zaaktype are returned by name
- **GIVEN** a zaak whose zaaktype configuration has the mail templates "Uitnodiging gesprek" and "Besluit verzonden"
- **WHEN** a behandelaar who can read the zaak asks for the mail templates of the zaak
- **THEN** ZAC returns "Besluit verzonden" and "Uitnodiging gesprek", in that order

#### Scenario: A zaaktype without mail templates gives an empty list
- **GIVEN** a zaak whose zaaktype configuration has no mail templates
- **WHEN** a behandelaar who can read the zaak asks for the mail templates of the zaak
- **THEN** ZAC returns an empty list

#### Scenario: A user without read rights on the zaak gets no templates
- **GIVEN** a zaak that a user is not allowed to read
- **WHEN** that user asks for the mail templates of the zaak
- **THEN** ZAC refuses the request

### Requirement: The mail dialog of a BPMN zaak offers the mail templates of the zaaktype

The 'E-mail versturen' dialog of a zaak of a BPMN zaaktype SHALL show a mail template dropdown with the mail
templates of the zaaktype, by name. The dropdown SHALL be optional. The dialog SHALL NOT show the dropdown when the
zaaktype has no mail templates, or for a zaak of a CMMN zaaktype.

#### Scenario: BPMN zaak with templates shows the dropdown
- **GIVEN** a zaak of a BPMN zaaktype whose configuration has two mail templates
- **WHEN** a behandelaar opens the 'E-mail versturen' dialog
- **THEN** the dialog shows a mail template dropdown with these two templates

#### Scenario: BPMN zaak without templates shows no dropdown
- **GIVEN** a zaak of a BPMN zaaktype whose configuration has no mail templates
- **WHEN** a behandelaar opens the 'E-mail versturen' dialog
- **THEN** the dialog shows no mail template dropdown, and the behandelaar can send the mail

#### Scenario: CMMN zaak shows no dropdown
- **GIVEN** a zaak of a CMMN zaaktype
- **WHEN** a behandelaar opens the 'E-mail versturen' dialog
- **THEN** the dialog shows no mail template dropdown, and the subject and body are filled as before this change

### Requirement: A chosen mail template fills the subject and the body

When the behandelaar chooses a mail template in the dropdown, the dialog SHALL replace the subject and the body
with those of the template, and SHALL offer the variables of that template. The behandelaar SHALL be able to change
the subject and the body before sending. ZAC SHALL send the mail with the subject and body in the dialog.

#### Scenario: Choosing a template fills the dialog
- **GIVEN** the 'E-mail versturen' dialog of a BPMN zaak with the mail template "Uitnodiging gesprek" in its dropdown
- **WHEN** the behandelaar chooses "Uitnodiging gesprek"
- **THEN** the subject and the body of the dialog are those of "Uitnodiging gesprek"

#### Scenario: Choosing another template replaces the text
- **GIVEN** the dialog shows the subject and body of "Uitnodiging gesprek"
- **WHEN** the behandelaar chooses "Besluit verzonden"
- **THEN** the subject and the body of the dialog are those of "Besluit verzonden"

#### Scenario: The edited text is sent
- **GIVEN** the behandelaar chose a mail template and changed the body
- **WHEN** the behandelaar sends the mail
- **THEN** ZAC sends the changed body, not the body of the template

### Requirement: The dialog starts from the general zaak mail template

When the dialog opens for a BPMN zaak, it SHALL start with the first mail template by name of kind "zaak algemeen"
in the zaaktype's list, and SHALL show that template as chosen. When the list has no such template, the dialog SHALL
start with the system mail template of that kind and with no template chosen.

#### Scenario: A general zaak mail template in the list is the start
- **GIVEN** a BPMN zaaktype whose list has a mail template "Algemeen bericht" of kind "zaak algemeen"
- **WHEN** a behandelaar opens the 'E-mail versturen' dialog of a zaak of that zaaktype
- **THEN** the dropdown shows "Algemeen bericht" as chosen, and the subject and body are those of that template

#### Scenario: Without a general zaak mail template the system template is the start
- **GIVEN** a BPMN zaaktype whose list has no mail template of kind "zaak algemeen"
- **WHEN** a behandelaar opens the 'E-mail versturen' dialog of a zaak of that zaaktype
- **THEN** no template is chosen in the dropdown, and the subject and body are those of the system mail template of
  kind "zaak algemeen"
