## MODIFIED Requirements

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
