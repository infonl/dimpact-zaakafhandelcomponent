## ADDED Requirements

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
