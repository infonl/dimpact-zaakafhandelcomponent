## ADDED Requirements

### Requirement: A beheerder sets the mail settings of a BPMN zaaktype

The admin screen SHALL show the mail step for a zaaktype configuration that is bound to a BPMN process definition.
In that step the beheerder SHALL be able to set the zaakafzenders, the mailtemplate koppelingen, and the automatic
confirmation of receipt with its template, sender and reply-to. The screen SHALL NOT show the intake and afronden
mail options for a BPMN process definition, because they belong to CMMN user event listeners.

#### Scenario: BPMN zaaktype shows the mail step
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder opens its configuration
- **THEN** the screen shows the process model, general, mail, zaak beëindiging and koppelingen steps
- **AND** the mail step shows the zaakafzenders, the mailtemplate koppelingen and the automatic confirmation of
  receipt, and no intake or afronden mail options

#### Scenario: Mail settings of a BPMN zaaktype are stored
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder adds two zaakafzenders, of which one is the default, links a mailtemplate, enables the
  automatic confirmation with a template and a sender, and saves
- **THEN** the stored configuration has these zaakafzenders, this koppeling and these confirmation email
  parameters, and the screen shows them when the beheerder opens the configuration again

### Requirement: The mail step of a BPMN zaaktype is validated as for CMMN

The screen SHALL apply the same validation to the mail step of both engines: there SHALL be one default
zaakafzender, and an enabled confirmation SHALL have a template and a sender. The screen SHALL NOT save a
configuration that fails this validation.

#### Scenario: A BPMN zaaktype without a default zaakafzender cannot be saved
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition and has no default zaakafzender
- **WHEN** a beheerder opens its configuration
- **THEN** the mail step shows an error, and the beheerder cannot save until they choose a default zaakafzender

#### Scenario: An enabled confirmation needs a template and a sender
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder enables the automatic confirmation of receipt without a template or without a sender
- **THEN** the mail step shows an error and the beheerder cannot save
