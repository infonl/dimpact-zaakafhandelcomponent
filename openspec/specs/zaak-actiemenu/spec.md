# zaak-actiemenu Specification

## Purpose

Describes which mail and besluit actions the action menu of a zaak offers for a CMMN case and a BPMN process alike,
the template choice in the mail dialog of a BPMN zaak, and when a zaak reports its confirmation of receipt as sent.

## Requirements
### Requirement: The action menu offers 'Bevestiging versturen' for both engines

The action menu of a zaak SHALL show 'Bevestiging versturen' when the employee may behandelen the zaak, the employee
may send the confirmation of receipt, and the confirmation of receipt was not sent yet. This SHALL apply in the same
way to a zaak with a CMMN case and a zaak with a BPMN process. The action SHALL disappear once the confirmation was
sent, by this action or automatically by ZAC.

#### Scenario: BPMN zaak without a sent confirmation
- **GIVEN** an open zaak with a BPMN process whose confirmation of receipt was not sent
- **AND** a behandelaar who may behandelen the zaak and send the confirmation of receipt
- **WHEN** the behandelaar opens the zaak
- **THEN** the action menu shows 'Bevestiging versturen'

#### Scenario: BPMN zaak after the behandelaar sent the confirmation
- **GIVEN** an open zaak with a BPMN process and a behandelaar who may send the confirmation of receipt
- **WHEN** the behandelaar sends the confirmation with 'Bevestiging versturen'
- **THEN** the action menu no longer shows 'Bevestiging versturen'

#### Scenario: BPMN zaak whose confirmation ZAC sent on creation from a productaanvraag
- **GIVEN** a zaak with a BPMN process that ZAC created from a productaanvraag, and for which ZAC sent the automatic
  confirmation of receipt that ZAPS enables
- **WHEN** a behandelaar opens the zaak
- **THEN** the action menu does not show 'Bevestiging versturen'

#### Scenario: BPMN zaak whose process sent the confirmation
- **GIVEN** a zaak with a BPMN process that sent the confirmation of receipt with `SendConfirmationEmailDelegate`
- **WHEN** a behandelaar opens the zaak
- **THEN** the action menu does not show 'Bevestiging versturen'

#### Scenario: CMMN zaak keeps its behaviour
- **GIVEN** an open zaak with a CMMN case whose confirmation of receipt was not sent
- **WHEN** a behandelaar who may send the confirmation opens the zaak
- **THEN** the action menu shows 'Bevestiging versturen', as before

### Requirement: A BPMN zaak does not report a sent confirmation of receipt as not sent

When ZAC sent the confirmation of receipt of a zaak with a BPMN process automatically, by the ZAPS confirmation or by
`SendConfirmationEmailDelegate`, the zaak SHALL report the confirmation as sent and SHALL NOT show the indicatie
'Ontvangstbevestiging niet verstuurd', also after its process has ended.

#### Scenario: The process sent the confirmation and ended later
- **GIVEN** a zaak with a BPMN process that sent the confirmation of receipt with `SendConfirmationEmailDelegate`
- **WHEN** the process ends and a behandelaar opens the zaak
- **THEN** the zaak does not show the indicatie 'Ontvangstbevestiging niet verstuurd'
- **AND** the action menu does not show 'Bevestiging versturen'

#### Scenario: ZAC sent the ZAPS confirmation and the process ended later
- **GIVEN** a zaak with a BPMN process for which ZAC sent the ZAPS confirmation on creation from a productaanvraag
- **WHEN** the process ends and a behandelaar opens the zaak
- **THEN** the zaak does not show the indicatie 'Ontvangstbevestiging niet verstuurd'

### Requirement: The action menu offers 'E-mail versturen' for both engines

The action menu of a zaak SHALL show 'E-mail versturen' when the employee may behandelen the zaak and may send an
email for it. This SHALL apply in the same way to a zaak with a CMMN case and a zaak with a BPMN process.

#### Scenario: BPMN zaak with a behandelaar who may send email
- **GIVEN** an open zaak with a BPMN process and a behandelaar who may behandelen the zaak and send email
- **WHEN** the behandelaar opens the zaak
- **THEN** the action menu shows 'E-mail versturen'

#### Scenario: BPMN zaak with an employee who may not send email
- **GIVEN** a zaak with a BPMN process and an employee who may not send email for it
- **WHEN** the employee opens the zaak
- **THEN** the action menu does not show 'E-mail versturen'

### Requirement: The mail dialog of a BPMN zaak offers the templates that ZAPS links to the zaaktype

The mail dialog of a zaak with a BPMN process SHALL show the same fields as the mail dialog of a CMMN zaak, filled in
the same way, plus a 'Sjabloon' choice. The choice SHALL offer the mailtemplates that the zaaktype configuration
links in ZAPS for the zaak mail kinds 'Zaak algemeen', 'Zaak ontvankelijk', 'Zaak niet ontvankelijk' and 'Zaak
afgehandeld'. It SHALL NOT offer templates linked for a task mail kind. Choosing a template SHALL replace the subject and the body with those of the template, and SHALL offer
the variables of that template. The behandelaar SHALL be able to send the mail without choosing a template. The mail
dialog of a CMMN zaak SHALL NOT show the 'Sjabloon' choice.

#### Scenario: BPMN zaak with two linked templates
- **GIVEN** a BPMN zaaktype whose configuration links template `A` for 'Zaak algemeen' and template `B` for 'Zaak
  afgehandeld'
- **WHEN** a behandelaar opens 'E-mail versturen' for a zaak of that zaaktype
- **THEN** the 'Sjabloon' choice offers `A` and `B`
- **AND** the subject and the body are filled as in the mail dialog of a CMMN zaak

#### Scenario: Choosing a template
- **GIVEN** the mail dialog of a BPMN zaak whose zaaktype links template `B`
- **WHEN** the behandelaar chooses `B`
- **THEN** the subject and the body are those of `B`, and the dialog offers the variables of `B`

#### Scenario: BPMN zaaktype without linked templates
- **GIVEN** a BPMN zaaktype whose configuration links no mailtemplates
- **WHEN** a behandelaar opens 'E-mail versturen' for a zaak of that zaaktype
- **THEN** the 'Sjabloon' choice offers no templates, and the behandelaar can still send the mail

#### Scenario: Task templates are not offered
- **GIVEN** a BPMN zaaktype whose configuration links template `A` for 'Zaak algemeen' and template `C` for 'Taak
  advies extern'
- **WHEN** a behandelaar opens 'E-mail versturen' for a zaak of that zaaktype
- **THEN** the 'Sjabloon' choice offers `A` and not `C`

#### Scenario: CMMN zaak has no template choice
- **GIVEN** a zaak with a CMMN case
- **WHEN** a behandelaar opens 'E-mail versturen'
- **THEN** the dialog shows no 'Sjabloon' choice, as before, and the behandelaar can send the mail

### Requirement: The action menu offers 'Besluit vastleggen' for both engines

The action menu of a zaak SHALL show 'Besluit vastleggen' when the zaak is open, the employee may behandelen it, the
zaaktype has at least one besluittype, and the zaak is not in its intake phase. This SHALL apply in the same way to a
zaak with a CMMN case and a zaak with a BPMN process.

#### Scenario: BPMN zaak of a zaaktype with a besluittype
- **GIVEN** an open zaak with a BPMN process, not in its intake phase, of a zaaktype with a besluittype
- **WHEN** a behandelaar who may behandelen the zaak opens it
- **THEN** the action menu shows 'Besluit vastleggen'

#### Scenario: BPMN zaak of a zaaktype without a besluittype
- **GIVEN** an open zaak with a BPMN process of a zaaktype without a besluittype
- **WHEN** a behandelaar opens the zaak
- **THEN** the action menu does not show 'Besluit vastleggen'

#### Scenario: BPMN zaak in its intake phase
- **GIVEN** an open zaak with a BPMN process whose status is 'Intake', of a zaaktype with a besluittype
- **WHEN** a behandelaar opens the zaak
- **THEN** the action menu does not show 'Besluit vastleggen', as for a CMMN zaak in its intake phase

