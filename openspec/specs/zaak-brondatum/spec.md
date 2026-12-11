# zaak-brondatum Specification

## Purpose
Defines how ZAC sets the brondatum (the start of the bewaartermijn) of a zaak when the zaak is closed and later by the
recordmanager, so that a zaak is destroyed at the right moment, whichever process model (CMMN or BPMN) runs the zaak.

## Requirements

### Requirement: The process model does not change the brondatum rules

ZAC SHALL apply the same brondatum rules to a zaak of a zaaktype that runs on a CMMN case model and to a zaak of a
zaaktype that runs on a BPMN process. Every requirement of this capability holds for both process models.

#### Scenario: Same result for a CMMN zaak and a BPMN zaak

- **WHEN** a CMMN zaak and a BPMN zaak are closed with a resultaattype with the same brondatum archiefprocedure and
  the same brondatum input
- **THEN** both zaken get the same einddatum, brondatum and vernietigingsdatum (archiefactiedatum)

### Requirement: A zaak with an unknown procestermijn closes without a vernietigingsdatum

When a zaak is closed with a resultaattype with afleidingswijze 'Eigenschap' and no brondatum is given, ZAC SHALL close
the zaak with today as einddatum and SHALL NOT write the brondatum eigenschap, so that the vernietigingsdatum of the
zaak stays empty. This holds for a CMMN zaak and a BPMN zaak alike: the brondatum in the 'Zaak afhandelen' dialog of a
CMMN zaak is optional too.

#### Scenario: BPMN process closes a zaak without a brondatum

- **WHEN** a BPMN process closes a zaak with a resultaattype with afleidingswijze 'Eigenschap' and gives no brondatum
- **THEN** the zaak is closed with today as einddatum
- **AND** the zaak has no brondatum eigenschap and no archiefactiedatum

#### Scenario: BPMN process closes a zaak with an empty brondatum

- **WHEN** a BPMN process closes a zaak with a resultaattype with afleidingswijze 'Eigenschap' and gives an empty
  brondatum value
- **THEN** ZAC treats it as no brondatum: the zaak is closed and its archiefactiedatum stays empty

### Requirement: A brondatum can be given when the zaak is closed

When a zaak is closed with a resultaattype with afleidingswijze 'Eigenschap' and a brondatum is given, ZAC SHALL write
the brondatum to the zaakeigenschap that the resultaattype names, so that the vernietigingsdatum is brondatum +
bewaartermijn. A BPMN process SHALL be able to give this brondatum when it closes the zaak, as the 'Zaak afhandelen'
dialog can for a CMMN zaak. A BPMN process SHALL give the brondatum in ISO notation: a date (`yyyy-MM-dd`), an ISO
date-time with an offset as form.io stores it, a `java.time.LocalDate` or a `java.util.Date`. ZAC SHALL refuse any
other value with its own validation message that the user sees, and SHALL leave the zaak open.

#### Scenario: BPMN process closes a zaak with a brondatum

- **WHEN** a BPMN process closes a zaak with a resultaattype with afleidingswijze 'Eigenschap' and gives a brondatum
  of today or later
- **THEN** the zaak is closed with today as einddatum
- **AND** the brondatum eigenschap of the zaak holds the given date
- **AND** the archiefactiedatum of the zaak is the given date + the bewaartermijn of the resultaattype

#### Scenario: Brondatum before the einddatum is refused

- **WHEN** a zaak is closed, by a BPMN process or by a user, with a brondatum before today
- **THEN** ZAC rejects the brondatum with the validation message that the brondatum may not be before the
  einddatum; the 'Zaak afhandelen' dialog shows this message at the brondatum field, and for a BPMN zaak the task
  form shows it in an error dialog when the user completes the task
- **AND** the zaak stays open, the user task stays open, and no brondatum eigenschap is written

#### Scenario: Brondatum of today is accepted

- **WHEN** a BPMN process closes a zaak with a resultaattype with afleidingswijze 'Eigenschap' and gives today as
  brondatum
- **THEN** the zaak is closed and the brondatum eigenschap of the zaak holds today

#### Scenario: Brondatum that is not a date is refused

- **WHEN** a BPMN process closes a zaak and gives a brondatum value that is not a date in ISO notation (for example
  `20270604`, `04-06-2027` or a number)
- **THEN** ZAC rejects the request with status 400 and the message "De brondatum is geen geldige datum."
- **AND** the task form shows this message in an error dialog when the user completes the task
- **AND** the zaak stays open, the user task stays open, and no brondatum eigenschap is written

#### Scenario: Brondatum for another afleidingswijze is ignored with a warning

- **WHEN** a BPMN process closes a zaak with a resultaattype whose afleidingswijze is not 'Eigenschap' and gives a
  brondatum
- **THEN** ZAC closes the zaak and does not write a brondatum eigenschap; Open Zaak derives the dates from the
  afleidingswijze
- **AND** ZAC logs a warning that names the zaak and the afleidingswijze

#### Scenario: No warning without a brondatum

- **WHEN** a BPMN process closes a zaak with a resultaattype whose afleidingswijze is not 'Eigenschap' and gives no
  brondatum or an empty brondatum
- **THEN** ZAC closes the zaak and logs no brondatum warning

### Requirement: A negatief resultaat starts the bewaartermijn at the einddatum

When a zaak with an unknown procestermijn is closed with a resultaattype with afleidingswijze 'Afgehandeld', the
vernietigingsdatum SHALL be the einddatum of the zaak + the bewaartermijn of the resultaattype, also when a BPMN
process closes the zaak.

#### Scenario: BPMN process closes a zaak with a negatief resultaat

- **WHEN** a BPMN process closes a zaak with a resultaattype with afleidingswijze 'Afgehandeld'
- **THEN** the zaak is closed with today as einddatum
- **AND** the archiefactiedatum of the zaak is today + the bewaartermijn of the resultaattype

### Requirement: The recordmanager can set the brondatum of a closed zaak later

The recordmanager SHALL see the action 'Brondatum zetten' on a closed zaak whose resultaattype has afleidingswijze
'Eigenschap' and that has no brondatum yet, whichever process model runs the zaak. Setting the brondatum SHALL write
the brondatum eigenschap without reopening the zaak and without changing its resultaat, so that the vernietigingsdatum
becomes brondatum + bewaartermijn. The brondatum SHALL NOT be before the einddatum of the zaak.

#### Scenario: Action shown on a closed BPMN zaak

- **WHEN** a recordmanager opens a closed zaak of a BPMN zaaktype whose resultaattype has afleidingswijze
  'Eigenschap' and that has no brondatum
- **THEN** the zaak menu shows the action 'Brondatum zetten'

#### Scenario: Action not shown once the brondatum is set

- **WHEN** a recordmanager opens a closed zaak of a BPMN zaaktype that already has a brondatum
- **THEN** the zaak menu does not show the action 'Brondatum zetten'

#### Scenario: Action not shown to other roles

- **WHEN** a user without the recordmanager role opens a closed zaak of a BPMN zaaktype without a brondatum
- **THEN** the zaak menu does not show the action 'Brondatum zetten'

#### Scenario: Recordmanager sets the brondatum of a closed BPMN zaak

- **WHEN** a recordmanager sets a brondatum on or after the einddatum for a closed zaak of a BPMN zaaktype without a
  brondatum
- **THEN** the brondatum eigenschap of the zaak holds the given date
- **AND** the archiefactiedatum of the zaak is the given date + the bewaartermijn of the resultaattype
- **AND** the zaak stays closed with the same resultaat
