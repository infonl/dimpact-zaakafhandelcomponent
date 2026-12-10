## Purpose

Defines which REST-facing exceptions represent an admin/deployment misconfiguration versus a genuine
caller error, and guarantees every REST exception response is logged at a level matching who is at
fault, so operators can detect broken configuration independently of the HTTP status returned to
the caller.

## Requirements

### Requirement: Every REST exception response is logged
The system SHALL log every exception handled by the REST exception mapper, including exceptions
resolved by returning an unmodified `WebApplicationException` status, at `Level.FINE` or higher.

#### Scenario: Plain WebApplicationException passthrough is logged
- **WHEN** a REST resource throws a `WebApplicationException` (or subclass) whose status family is
  not `SERVER_ERROR`
- **THEN** the system SHALL log the exception at `Level.FINE` or higher before returning the response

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

### Requirement: Reference table lookup status depends on whether the code is caller-supplied
A reference table lookup by a code or id taken from caller-supplied request input (a path or query
parameter) SHALL return HTTP 404 on a miss. A reference table lookup by a hardcoded system reference
table code, where no request parameter names the table, SHALL return HTTP 500 and be logged at
`Level.SEVERE` on a miss.

#### Scenario: Caller-supplied reference table id not found
- **WHEN** a request looks up a reference table by an id or code taken from a path parameter
- **AND** no reference table with that id or code exists
- **THEN** the system SHALL return HTTP 404

#### Scenario: Hardcoded system reference table not configured
- **WHEN** the system looks up a reference table using a hardcoded system reference table code, with
  no corresponding request parameter
- **AND** no reference table with that code exists
- **THEN** the system SHALL return HTTP 500 and log the failure at `Level.SEVERE`

### Requirement: Stale Keycloak group or user references are logged without changing the response
When a groepId or userId persisted on a zaak or task no longer resolves in Keycloak, the system SHALL
continue to return a placeholder identity (the id, without name or attributes) with an HTTP 200
response, and SHALL additionally log the miss at `Level.WARNING` or higher.

#### Scenario: Persisted group reference no longer exists in Keycloak
- **WHEN** a zaak's persisted groepId is looked up and no matching group exists in Keycloak
- **THEN** the system SHALL return a placeholder group containing only that id, with HTTP 200
- **AND** the system SHALL log the miss at `Level.WARNING` or higher

#### Scenario: Persisted user reference no longer exists in Keycloak
- **WHEN** a zaak's persisted behandelaar userId is looked up and no matching user exists in Keycloak
- **THEN** the system SHALL return a placeholder user containing only that id, with HTTP 200
- **AND** the system SHALL log the miss at `Level.WARNING` or higher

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

### Requirement: A first save of a zaaktype configuration that loses to a concurrent first save is answered with 409

When a request stores the first configuration of a zaaktype version and fails because a concurrent request stored
the first configuration of the same zaaktype version, the system SHALL answer 409 with the error code
`msg.error.concurrent.update`, store nothing of the failed request, and log the conflict at `Level.FINE` without its
stack trace.

#### Scenario: Two beheerders store the first configuration of a zaaktype version at the same time
- **GIVEN** a zaaktype version without a zaaktype configuration
- **WHEN** two requests store a configuration of that zaaktype version at the same time, and the database refuses
  the second because the first already stored one
- **THEN** the first request is answered 200 and its configuration is stored
- **AND** the second request is answered 409 with the error code `msg.error.concurrent.update`, and nothing of it is
  stored

#### Scenario: The conflict of a concurrent first save surfaces at the commit of the transaction
- **WHEN** the refusal of the database surfaces at the commit of the transaction, wrapped in other exceptions
- **THEN** the system still answers 409 with the error code `msg.error.concurrent.update`
- **AND** the response and the log record hold no SQL text

### Requirement: Other constraint violations are not answered as a concurrent change

A violation of any database constraint other than the uniqueness of the zaaktype version of a zaaktype
configuration SHALL keep its current answer, so that a request with invalid input is never reported as a concurrent
change.

#### Scenario: A violation of another unique constraint
- **WHEN** a request fails on a database constraint other than the uniqueness of the zaaktype version of a zaaktype
  configuration
- **THEN** the system SHALL answer as it did before this change, and not with 409 `msg.error.concurrent.update`

### Requirement: A change that conflicts with a concurrent change is answered with 409

When a request fails because another request changed the same stored data at the same time, the system SHALL answer
409 with an error code that tells the user that nothing was stored and to reload the page, instead of a 500. It
SHALL store nothing of the failed request and SHALL log the conflict at `Level.FINE` without its stack trace.

#### Scenario: Two beheerders store the same zaaktype configuration at the same time
- **GIVEN** a stored zaaktype configuration
- **WHEN** two requests store a changed version of that configuration at the same time, and the database refuses
  the second because of the first
- **THEN** the first request is answered 200 and its configuration is stored
- **AND** the second request is answered 409 with the error code `msg.error.concurrent.update`, and nothing of it
  is stored

#### Scenario: The conflict is wrapped by the transaction
- **WHEN** the conflict of a concurrent change surfaces at the commit of the transaction, wrapped in another
  exception
- **THEN** the system still answers 409 with the error code `msg.error.concurrent.update`
