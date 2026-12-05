## ADDED Requirements

### Requirement: ZAC sets up a brondatum field in a form.io task form

ZAC SHALL offer the form.io extension `ZAC_brondatum`: a form.io date field with the attribute `ZAC_TYPE` set to
`ZAC_brondatum`. ZAC SHALL set the label and the minimum date of that field itself, so that the form JSON of the
gemeente contains no validation, logic or JavaScript for the brondatum. ZAC SHALL NOT change whether the field is
shown: the field is shown as the gemeente put it in the form. The field stores its value in the ISO notation that
form.io uses for a date field, which `UpdateZaakJavaDelegate` accepts as brondatum.

#### Scenario: Form with a brondatum field renders

- **WHEN** a user opens a task whose form.io form has a date field with `ZAC_TYPE` `ZAC_brondatum`
- **THEN** the form shows the date field and does not show the message 'Undefined ZAC_TYPE'

#### Scenario: Chosen value reaches the delegate

- **WHEN** the user chooses a brondatum in the `ZAC_brondatum` field and completes the task, and the process passes
  that process variable as `brondatum` to `UpdateZaakJavaDelegate`
- **THEN** the zaak is closed with the chosen date as brondatum

### Requirement: The brondatum field knows its resultaattype from a fixed value or a variable

The attribute `ZAC_RESULTAATTYPE` of a `ZAC_brondatum` field SHALL name the resultaattype whose eigenschap gives the
label, in one of three forms, as the field `resultaattypeOmschrijving` of `UpdateZaakJavaDelegate` can be a fixed
value or a variable:

- a fixed omschrijving of a resultaattype of the zaaktype, for example `Opgelegd - Eigenschap`;
- `{{ data.<key> }}`: the value of a field of the same form, for example a `ZAC_resultaat` select; the label follows
  each change of that value;
- `{{ zaak.zaakdata.<key> }}`: a process variable of the zaak, resolved when the task opens.

#### Scenario: Fixed resultaattype

- **WHEN** a `ZAC_brondatum` field has `ZAC_RESULTAATTYPE` `Opgelegd - Eigenschap`
- **THEN** the field uses the resultaattype 'Opgelegd - Eigenschap' for its label

#### Scenario: Resultaattype chosen in the same form

- **WHEN** a `ZAC_brondatum` field has `ZAC_RESULTAATTYPE` `{{ data.ZK_Result }}` and the user chooses a
  resultaattype in the field `ZK_Result`
- **THEN** the field uses the chosen resultaattype for its label, and follows every later change of `ZK_Result`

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

- **WHEN** the resultaattype has another afleidingswijze than 'Eigenschap'
- **THEN** the brondatum field is still shown, with the label 'Zaak archivering brondatum'

#### Scenario: No resultaattype known

- **WHEN** the field has no `ZAC_RESULTAATTYPE`, its value names no resultaattype of the zaaktype, or the field it
  names is still empty
- **THEN** the brondatum field has the label 'Zaak archivering brondatum'

#### Scenario: Resultaattypes cannot be loaded

- **WHEN** ZAC cannot load the resultaattypes of the zaaktype, for example because Open Zaak is not available
- **THEN** the form still opens, and the brondatum field has the label 'Zaak archivering brondatum' and the minimum
  date of today

### Requirement: The brondatum field offers no date before the einddatum

The date picker of the `ZAC_brondatum` field SHALL NOT offer a date before today, which is the einddatum that the
zaak gets when the process closes it. Today SHALL be offered. The backend validation of `zaak-brondatum` stays the
guard.

#### Scenario: Date before today cannot be picked

- **WHEN** the user opens the date picker of the `ZAC_brondatum` field
- **THEN** days before today cannot be chosen, and today and later days can
