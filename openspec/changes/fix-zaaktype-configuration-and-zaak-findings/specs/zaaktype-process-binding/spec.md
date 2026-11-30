## ADDED Requirements

### Requirement: A binding names a definition that is deployed

The system SHALL refuse to store a configuration bound to a CMMN case definition that is not deployed, whether the
binding is new, changed or unchanged, with a 400 response whose error code tells that the CMMN case definition cannot
be found, and SHALL store nothing of it. This matches the existing refusal of a new or changed binding to a BPMN
process definition without an active version.

#### Scenario: A CMMN case definition that does not exist is rejected
- **GIVEN** a configuration without a binding, or with a binding and no zaak of its zaaktype version
- **WHEN** a beheerder saves it with a CMMN case definition key that no deployed case definition has
- **THEN** the system answers 400 with the error code `msg.error.cmmn.case.definition.not.found`
- **AND** the configuration keeps its binding and its other settings

#### Scenario: An unchanged binding to a CMMN case definition that is no longer deployed is rejected
- **GIVEN** a configuration bound to a CMMN case definition key that no deployed case definition has any more
- **WHEN** a beheerder saves it with the same key and other changed settings
- **THEN** the system answers 400 with the error code `msg.error.cmmn.case.definition.not.found`, instead of a 500
- **AND** nothing of the request is stored

#### Scenario: A deployed CMMN case definition is accepted
- **GIVEN** a configuration without a binding, and no zaak of its zaaktype version
- **WHEN** a beheerder saves it with the key of a deployed CMMN case definition
- **THEN** the configuration is bound to CMMN with that key

### Requirement: A definition key holds no control characters

The system SHALL refuse a configuration whose process definition key holds a control character, such as a NUL or a
line feed, with a 400 response with the error code `msg.error.validation.generic`, before it looks the key up. The
response SHALL hold no database or query text, and the OpenAPI specification of the configuration SHALL not change.

#### Scenario: A BPMN key with a NUL character is rejected
- **WHEN** a beheerder saves a configuration with a BPMN process definition key that holds a NUL character
- **THEN** the system answers 400 with the error code `msg.error.validation.generic`
- **AND** the response holds no SQL text, and the stored configuration is unchanged

#### Scenario: A CMMN key with a line feed is rejected
- **WHEN** a beheerder saves a configuration with a CMMN case definition key that holds a line feed
- **THEN** the system answers 400 with the error code `msg.error.validation.generic`
- **AND** the stored configuration is unchanged

### Requirement: A zaak is created in Open Zaak only when its process can start

When a user creates a zaak through the REST API, the system SHALL check that the zaaktype has a configuration with a
process binding, and that its engine can start the process of the zaak, before it creates anything in Open Zaak.
When the engine cannot start the process, the system SHALL answer 409 with an error code that tells the beheerder
what to set up, and create nothing.

#### Scenario: CMMN zaaktype without the statustype Intake
- **GIVEN** a zaaktype that is bound to CMMN and has no statustype with the omschrijving "Intake"
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 409 with the error code `msg.error.zaaktype.has.no.statustype.intake`
- **AND** no zaak, rol or status is created in Open Zaak, and no CMMN case is started

#### Scenario: CMMN zaaktype whose case definition is no longer deployed
- **GIVEN** a zaaktype that is bound to CMMN with a case definition key that no deployed case definition has
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 409 with the error code `msg.error.cmmn.case.definition.not.found`
- **AND** no zaak is created in Open Zaak

#### Scenario: BPMN zaaktype whose process definition has no active version
- **GIVEN** a zaaktype that is bound to BPMN with a process definition key that has no active version
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 409 with the error code `msg.error.bpmn.process.definition.not.found`
- **AND** no zaak is created in Open Zaak

#### Scenario: Zaaktype whose configuration has no process binding
- **GIVEN** a zaaktype with a configuration that is not bound to a process engine
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 500 with the error code `msg.error.zaaktype.configuration.not.found`, as it does now
- **AND** no zaak is created in Open Zaak

#### Scenario: CMMN zaaktype that is set up completely
- **GIVEN** a zaaktype that is bound to a deployed CMMN case definition and has the statustype "Intake"
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the zaak is created in Open Zaak with the status "Intake", and its CMMN case is started
