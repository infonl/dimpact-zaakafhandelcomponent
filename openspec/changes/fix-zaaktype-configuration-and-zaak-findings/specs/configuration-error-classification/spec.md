## ADDED Requirements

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

### Requirement: A gap that a setup check finds before ZAC acts on a zaaktype is answered with 409

When ZAC checks the functional setup of a zaaktype before it creates a zaak or starts its process, and the check finds
a gap that a functioneel beheerder fixes, the system SHALL answer 409 with an error code that names the gap, and SHALL
log it at `Level.WARNING` without its stack trace. Storing a configuration is not covered: it stays input validation
(400 at `Level.FINE`). Other failures caused by the setup of a zaaktype keep their current status.

#### Scenario: A zaak of a CMMN zaaktype without the statustype Intake
- **WHEN** a user creates a zaak of a CMMN zaaktype that has no statustype "Intake"
- **THEN** the system SHALL return HTTP 409 with the error code `msg.error.zaaktype.has.no.statustype.intake`
- **AND** the system SHALL log the failure at `Level.WARNING`

#### Scenario: A zaak of a BPMN zaaktype whose process definition has no active version
- **WHEN** a user creates a zaak of a BPMN zaaktype whose bound process definition has no active version
- **THEN** the system SHALL return HTTP 409 with the error code `msg.error.bpmn.process.definition.not.found`
- **AND** the system SHALL log the failure at `Level.WARNING`

#### Scenario: Storing a configuration bound to a case definition that is gone is input validation
- **WHEN** a beheerder stores a configuration bound to a CMMN case definition that is no longer deployed
- **THEN** the system SHALL return HTTP 400 with the error code `msg.error.cmmn.case.definition.not.found`
- **AND** the system SHALL log the failure at `Level.FINE`, not at `Level.WARNING`

#### Scenario: Another failure caused by the setup of a zaaktype keeps its status
- **WHEN** a request fails because the zaaktype misses a setup that no check of this requirement covers, such as an
  eindstatus when a zaak is closed
- **THEN** the system SHALL answer with the status and log level it had before this requirement

## MODIFIED Requirements

### Requirement: Misconfiguration-only exceptions are classified as server errors
An exception SHALL be classified as a server error (HTTP 500) and logged at `Level.SEVERE` when no
caller-supplied input can cause it to be thrown — only an admin or deployment configuration gap can.
A gap that a setup check finds before ZAC acts on a zaaktype is not such an exception: it is answered with
HTTP 409, as the requirement on those checks describes.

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

#### Scenario: Zaaktype without a configuration
- **WHEN** a user creates a zaak of a zaaktype that has no configuration, or whose configuration has no process
  binding
- **THEN** the system SHALL return HTTP 500 with the error code `msg.error.zaaktype.configuration.not.found` and log
  the failure at `Level.SEVERE`
