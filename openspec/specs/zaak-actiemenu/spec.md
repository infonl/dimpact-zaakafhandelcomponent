# zaak-actiemenu Specification

## Purpose

Describes which mail and besluit actions the action menu of a zaak offers, for a CMMN case and a BPMN process
alike.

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

#### Scenario: CMMN zaak keeps its behaviour
- **GIVEN** an open zaak with a CMMN case whose confirmation of receipt was not sent
- **WHEN** a behandelaar who may send the confirmation opens the zaak
- **THEN** the action menu shows 'Bevestiging versturen', as before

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

#### Scenario: BPMN zaak opens the mail dialog of a CMMN zaak
- **GIVEN** an open zaak with a BPMN process and a behandelaar who may send email
- **WHEN** the behandelaar chooses 'E-mail versturen'
- **THEN** the same mail dialog opens as for a zaak with a CMMN case, without a choice of mail template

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

