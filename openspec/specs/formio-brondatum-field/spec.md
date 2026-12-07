# formio-brondatum-field Specification

## Purpose
Defines the form.io ZAC extension `ZAC_brondatum`: a brondatum field in a BPMN task form whose label, minimum date and
showing ZAC sets itself, so that a gemeente adds the field with attributes only and writes no validation, logic or
JavaScript.

## Requirements

### Requirement: ZAC sets up a brondatum field in a form.io task form

ZAC SHALL offer the form.io extension `ZAC_brondatum`: a form.io date field with the attribute `ZAC_TYPE` set to
`ZAC_brondatum`. ZAC SHALL set the label, the minimum date and, when the field has `ZAC_TOON_BRONDATUM`, the showing
and hiding of that field itself, so that the form JSON of the gemeente contains no validation, logic or JavaScript for
the brondatum. The field stores its value in the ISO notation that form.io uses for a date field, which
`UpdateZaakJavaDelegate` accepts as brondatum.

#### Scenario: Form with a brondatum field renders

- **WHEN** a user opens a task whose form.io form has a date field with `ZAC_TYPE` `ZAC_brondatum`
- **THEN** the form does not show the message 'Undefined ZAC_TYPE'

#### Scenario: Chosen value reaches the delegate

- **WHEN** the user chooses a brondatum in the `ZAC_brondatum` field and completes the task, and the process passes
  that process variable as `brondatum` to `UpdateZaakJavaDelegate`
- **THEN** the zaak is closed with the chosen date as brondatum

### Requirement: The brondatum field knows its resultaattype

ZAC SHALL take the resultaattype that gives the label of a `ZAC_brondatum` field from one of its attributes, as the
field `resultaattypeOmschrijving` of `UpdateZaakJavaDelegate` can be a fixed value or a variable:

- `ZAC_TOON_BRONDATUM`: the key of a field of the same form in which the user chooses the resultaattype, for example
  a `ZAC_resultaat` select `ZK_Result`. The field follows each change of that value.
- `ZAC_RESULTAATTYPE` with a fixed omschrijving of a resultaattype of the zaaktype, for example
  `Opgelegd - Eigenschap`.
- `ZAC_RESULTAATTYPE` with `{{ zaak.zaakdata.<key> }}`: a process variable of the zaak, resolved when the task opens.

#### Scenario: Resultaattype chosen in the same form

- **WHEN** a `ZAC_brondatum` field has `ZAC_TOON_BRONDATUM` `ZK_Result` and the user chooses a resultaattype in the
  field `ZK_Result`
- **THEN** the field uses the chosen resultaattype for its label, and follows every later change of `ZK_Result`

#### Scenario: Fixed resultaattype

- **WHEN** a `ZAC_brondatum` field has `ZAC_RESULTAATTYPE` `Opgelegd - Eigenschap`
- **THEN** the field uses the resultaattype 'Opgelegd - Eigenschap' for its label

#### Scenario: Resultaattype from the zaakdata

- **WHEN** a `ZAC_brondatum` field has `ZAC_RESULTAATTYPE` `{{ zaak.zaakdata.ZK_Result }}` and an earlier task stored
  a resultaattype omschrijving in the process variable `ZK_Result`
- **THEN** the field uses that resultaattype for its label

### Requirement: The label of the brondatum field is the definitie of the eigenschap

The label of the `ZAC_brondatum` field SHALL be the 'Definitie' of the zaaktype eigenschap that the resultaattype
names as datumkenmerk, when the afleidingswijze of that resultaattype is 'Eigenschap' and the definitie is filled in
Open Zaak. In every other case the label SHALL be 'Zaak archivering brondatum'.

#### Scenario: Eigenschap with a definitie

- **WHEN** the resultaattype has afleidingswijze 'Eigenschap' and its eigenschap has the definitie 'Einddatum
  gebiedsverbod'
- **THEN** the brondatum field has the label 'Einddatum gebiedsverbod'

#### Scenario: Eigenschap without a definitie

- **WHEN** the resultaattype has afleidingswijze 'Eigenschap' and its eigenschap has an empty definitie
- **THEN** the brondatum field has the label 'Zaak archivering brondatum'

#### Scenario: Other afleidingswijze

- **WHEN** the resultaattype of a field with `ZAC_RESULTAATTYPE` has another afleidingswijze than 'Eigenschap'
- **THEN** the brondatum field is shown with the label 'Zaak archivering brondatum'

#### Scenario: No resultaattype known

- **WHEN** the field has neither `ZAC_TOON_BRONDATUM` nor `ZAC_RESULTAATTYPE`, or `ZAC_RESULTAATTYPE` names no
  resultaattype of the zaaktype
- **THEN** the brondatum field is shown with the label 'Zaak archivering brondatum'

#### Scenario: Resultaattypes cannot be loaded

- **WHEN** ZAC cannot load the resultaattypes of the zaaktype, for example because Open Zaak is not available
- **THEN** the form still opens, and the brondatum field is shown with the label 'Zaak archivering brondatum' and the
  minimum date of today

### Requirement: The brondatum field is shown only for a chosen resultaattype with afleidingswijze 'Eigenschap'

When a `ZAC_brondatum` field has `ZAC_TOON_BRONDATUM`, ZAC SHALL show the field only while the resultaattype chosen in
the named field has afleidingswijze 'Eigenschap', and SHALL hide it otherwise. A hidden field SHALL send no brondatum
when the task is completed. ZAC SHALL do this with form.io's own conditional (`conditional.json`), so it replaces a
show/hide rule of the gemeente on that field. Without `ZAC_TOON_BRONDATUM`, ZAC SHALL NOT change whether the field is
shown. The backend rules of `zaak-brondatum` stay the same: a brondatum for another afleidingswijze is ignored and
logged.

#### Scenario: No resultaattype chosen yet

- **WHEN** the form opens and the field that `ZAC_TOON_BRONDATUM` names is empty
- **THEN** the brondatum field is hidden

#### Scenario: Resultaattype with 'Eigenschap' chosen

- **WHEN** the user chooses a resultaattype with afleidingswijze 'Eigenschap' in the field that `ZAC_TOON_BRONDATUM`
  names
- **THEN** the brondatum field is shown, with the definitie of the eigenschap as label

#### Scenario: Other resultaattype chosen after a brondatum was filled in

- **WHEN** the user chooses a resultaattype with afleidingswijze 'Eigenschap', fills in a brondatum, and then chooses
  a resultaattype with another afleidingswijze
- **THEN** the brondatum field is hidden
- **AND** when the user chooses the resultaattype with 'Eigenschap' again, the brondatum field is empty
- **AND** completing the task with the other resultaattype sends no brondatum

#### Scenario: Field without ZAC_TOON_BRONDATUM

- **WHEN** a `ZAC_brondatum` field has `ZAC_RESULTAATTYPE` and no `ZAC_TOON_BRONDATUM`
- **THEN** the brondatum field is shown whatever the resultaattype, unless a show/hide rule of the gemeente hides it

### Requirement: The brondatum field offers no date before the einddatum

The date picker of the `ZAC_brondatum` field SHALL NOT offer a date before today, which is the einddatum that the
zaak gets when the process closes it. Today SHALL be offered. The backend validation of `zaak-brondatum` stays the
guard.

#### Scenario: Date before today cannot be picked

- **WHEN** the user opens the date picker of the `ZAC_brondatum` field
- **THEN** days before today cannot be chosen, and today and later days can
