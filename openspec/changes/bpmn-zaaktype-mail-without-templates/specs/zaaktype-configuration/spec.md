# Spec Delta

## MODIFIED Requirements

### Requirement: A beheerder sets the mail settings of a BPMN zaaktype

The admin screen SHALL show the mail step for a zaaktype configuration that is bound to a BPMN process definition.
In that step the beheerder SHALL be able to set the zaakafzenders and the automatic confirmation of receipt with its
template, sender and reply-to. The screen SHALL NOT show the mailtemplate koppelingen, nor the intake and afronden
mail options, for a BPMN process definition, because they belong to the steps of a CMMN case definition. ZAC SHALL
store the configuration of a BPMN zaaktype without mailtemplate koppelingen.

#### Scenario: BPMN zaaktype shows the mail step
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder opens its configuration
- **THEN** the screen shows the process model, general, mail, zaak beëindiging and koppelingen steps
- **AND** the mail step shows the zaakafzenders and the automatic confirmation of receipt, and no mailtemplate
  koppelingen and no intake or afronden mail options

#### Scenario: Mail settings of a BPMN zaaktype are stored
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder adds two zaakafzenders, of which one is the default, enables the automatic confirmation with
  a template and a sender, and saves
- **THEN** the stored configuration has these zaakafzenders and these confirmation email parameters, and the screen
  shows them when the beheerder opens the configuration again

#### Scenario: A stored mailtemplate koppeling of a BPMN zaaktype is removed on save
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition and has a mailtemplate koppeling
- **WHEN** a beheerder saves the configuration
- **THEN** the stored configuration has no mailtemplate koppelingen, so that a koppeling that the screen does not
  show never keeps a mail template from being deleted

#### Scenario: CMMN zaaktype keeps the mailtemplate koppelingen
- **GIVEN** a zaaktype whose configuration is bound to a CMMN case definition
- **WHEN** a beheerder opens the mail step
- **THEN** it shows the mailtemplate koppelingen per mail kind
