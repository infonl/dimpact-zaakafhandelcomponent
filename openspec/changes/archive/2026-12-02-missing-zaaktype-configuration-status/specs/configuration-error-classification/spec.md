## MODIFIED Requirements

### Requirement: Misconfiguration-only exceptions are classified as server errors
An exception SHALL be classified as a server error (HTTP 500) and logged at `Level.SEVERE` when no
caller-supplied input can cause it to be thrown — only a deployment or integration configuration gap can.
A gap in the functional setup of a zaaktype, which a functioneel beheerder can fix in ZAC, is not a server
error; see "A gap in the functional setup of a zaaktype is answered with a conflict".

#### Scenario: SmartDocuments feature disabled
- **WHEN** a document-creation request is handled while the SmartDocuments integration is disabled
  by deployment configuration
- **THEN** the system SHALL return HTTP 500 and log the failure at `Level.SEVERE`

#### Scenario: SmartDocuments template or group not found upstream
- **WHEN** a zaaktype's configured SmartDocuments template or group id no longer exists in
  SmartDocuments
- **THEN** the system SHALL return HTTP 500 and log the failure at `Level.SEVERE`

#### Scenario: BRP protocollering configuration invalid
- **WHEN** the configured BRP doelbinding/protocollering values do not form a valid configuration
- **THEN** the system SHALL return HTTP 500 and log the failure at `Level.SEVERE`

## ADDED Requirements

### Requirement: A gap in the functional setup of a zaaktype is answered with a conflict
When a request cannot be handled because of a gap in the setup of a zaaktype that a functioneel beheerder can fix in
ZAC, such as a missing zaaktype configuration or a BPMN process definition or task form that cannot be found, the
system SHALL answer HTTP 409 with an error code that names the gap, log the failure at `Level.WARNING`, and change
nothing.

#### Scenario: A zaak whose zaaktype has no configuration is updated
- **GIVEN** a zaak whose zaaktype has no zaaktype configuration in ZAC
- **WHEN** a user who may change the zaak updates it through the REST API
- **THEN** the system SHALL return HTTP 409 with the error code `msg.error.zaaktype.of.zaak.not.set.up`
- **AND** the system SHALL log the failure at `Level.WARNING`
- **AND** the zaak SHALL be unchanged in Open Zaak

#### Scenario: The intake of a zaak whose zaaktype has no configuration is closed as niet-ontvankelijk
- **GIVEN** a zaak whose zaaktype has no zaaktype configuration in ZAC
- **WHEN** a user who may start tasks of the zaak closes its intake as niet-ontvankelijk
- **THEN** the system SHALL return HTTP 409 with the error code `msg.error.zaaktype.of.zaak.not.set.up`
- **AND** the system SHALL log the failure at `Level.WARNING`
- **AND** the zaak SHALL not be closed, its case SHALL not record it as niet-ontvankelijk, and the user event
  listener SHALL not be triggered

#### Scenario: The intake of a zaak whose zaaktype has no configuration is closed as ontvankelijk
- **GIVEN** a zaak whose zaaktype has no zaaktype configuration in ZAC
- **WHEN** a user who may start tasks of the zaak closes its intake as ontvankelijk
- **THEN** the system SHALL handle the request as before, because closing the intake as ontvankelijk does not need
  the zaaktype configuration

#### Scenario: A BPMN process definition that cannot be found
- **WHEN** a request needs a BPMN process definition or task form that cannot be found
- **THEN** the system SHALL return HTTP 409 with the error code of the missing process definition or task form
- **AND** the system SHALL log the failure at `Level.WARNING`

### Requirement: A zaaktype configuration looked up by a caller-supplied zaaktype UUID is not found with a 404
When a request names a zaaktype by a UUID in its path and the system has no zaaktype configuration for that UUID, the
system SHALL answer HTTP 404 with the error code `msg.error.zaaktype.configuration.not.found`, log the failure at
`Level.FINE`, and change nothing.

#### Scenario: SmartDocuments mappings are stored for a zaaktype without configuration
- **GIVEN** a zaaktype UUID for which ZAC has no zaaktype configuration
- **WHEN** a beheerder stores SmartDocuments template mappings for that zaaktype UUID
- **THEN** the system SHALL return HTTP 404 with the error code `msg.error.zaaktype.configuration.not.found`
- **AND** the system SHALL log the failure at `Level.FINE`
- **AND** no SmartDocuments template mapping SHALL be stored or deleted
