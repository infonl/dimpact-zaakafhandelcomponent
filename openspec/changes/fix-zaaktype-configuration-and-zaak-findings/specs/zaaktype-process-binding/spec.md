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

### Requirement: A zaaktype is offered for zaak creation only when its process can start

The system SHALL offer a zaaktype for zaak creation, in the list of zaaktypes and when its creation settings are read,
only when the engine it is bound to can start its process, besides the existing conditions: for CMMN the bound case
definition is deployed, for BPMN the bound process definition has an active version.

#### Scenario: A BPMN zaaktype whose process definition has no active version is not offered
- **GIVEN** a zaaktype that is bound to BPMN with a process definition key that has no active version
- **WHEN** a user who may start zaken of that zaaktype lists the zaaktypes for zaak creation
- **THEN** the list does not hold that zaaktype

#### Scenario: A CMMN zaaktype whose case definition is not deployed is not offered
- **GIVEN** a zaaktype that is bound to CMMN with a case definition key that no deployed case definition has
- **WHEN** a user who may start zaken of that zaaktype lists the zaaktypes for zaak creation
- **THEN** the list does not hold that zaaktype

#### Scenario: A zaaktype whose process can start is offered as before
- **GIVEN** a zaaktype that is set up completely and bound to a deployed CMMN case definition or to a BPMN process
  definition with an active version
- **WHEN** a user who may start zaken of that zaaktype lists the zaaktypes for zaak creation
- **THEN** the list holds that zaaktype

### Requirement: A zaak is created only of a zaaktype that is offered for zaak creation

When a user creates a zaak through the REST API, the system SHALL refuse a zaaktype that is not offered for zaak
creation before it creates anything in Open Zaak. It SHALL answer a zaaktype that is not valid today in the default
catalogus with a 400 response with the error code `msg.error.zaaktype.not.offered.for.zaak.creation`, and a zaaktype
that is not set up for zaak creation with a 409 response with the error code
`msg.error.zaaktype.not.set.up.for.zaak.creation`. A user who may not start zaken of the zaaktype SHALL keep getting a
403.

#### Scenario: CMMN zaaktype without the statustype Intake
- **GIVEN** a zaaktype that is bound to CMMN and has no statustype with the omschrijving "Intake"
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 409 with the error code `msg.error.zaaktype.not.set.up.for.zaak.creation`
- **AND** no zaak, rol or status is created in Open Zaak, and no CMMN case is started

#### Scenario: CMMN zaaktype whose case definition is no longer deployed
- **GIVEN** a zaaktype that is bound to CMMN with a case definition key that no deployed case definition has
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 409 with the error code `msg.error.zaaktype.not.set.up.for.zaak.creation`
- **AND** no zaak is created in Open Zaak

#### Scenario: BPMN zaaktype whose process definition has no active version
- **GIVEN** a zaaktype that is bound to BPMN with a process definition key that has no active version
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 409 with the error code `msg.error.zaaktype.not.set.up.for.zaak.creation`
- **AND** no zaak is created in Open Zaak

#### Scenario: Zaaktype of another catalogus
- **GIVEN** a zaaktype that is set up completely, in another catalogus than the default catalogus of ZAC
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 400 with the error code `msg.error.zaaktype.not.offered.for.zaak.creation`
- **AND** no zaak is created in Open Zaak

#### Scenario: A user who may not start zaken of the zaaktype
- **GIVEN** a zaaktype that the user has no start role for
- **WHEN** the user creates a zaak of that zaaktype through the REST API
- **THEN** the system answers 403, as before, whether or not the zaaktype is offered for zaak creation

#### Scenario: CMMN zaaktype that is set up completely
- **GIVEN** a zaaktype that is bound to a deployed CMMN case definition and has the statustype "Intake"
- **WHEN** a user creates a zaak of that zaaktype through the REST API
- **THEN** the zaak is created in Open Zaak with the status "Intake", and its CMMN case is started

## MODIFIED Requirements

### Requirement: A zaak starts in the engine its zaaktype is bound to

When ZAC creates a zaak, through the REST API or from a productaanvraag, the system SHALL start the process of
that zaak in the engine that the zaaktype configuration is bound to, with the bound definition key. When the
zaaktype has no configuration, or its configuration has no process binding, the system SHALL refuse to create
the zaak.

#### Scenario: Zaak of a CMMN zaaktype starts a CMMN case
- **WHEN** a user creates a zaak of a zaaktype that is bound to CMMN with case definition `C`
- **THEN** a CMMN case of definition `C` is started for the zaak, and no BPMN process is started

#### Scenario: Zaak of a BPMN zaaktype starts a BPMN process
- **WHEN** a user creates a zaak of a zaaktype that is bound to BPMN with process definition key `K`
- **THEN** a BPMN process of definition `K` is started for the zaak, and no CMMN case is started

#### Scenario: Zaaktype without a configuration
- **WHEN** a user creates a zaak through the REST API of a zaaktype that has no configuration, or whose
  configuration has no process binding
- **THEN** the request fails with a 409 response with the error code
  `msg.error.zaaktype.not.set.up.for.zaak.creation`, and no zaak is created in Open Zaak
