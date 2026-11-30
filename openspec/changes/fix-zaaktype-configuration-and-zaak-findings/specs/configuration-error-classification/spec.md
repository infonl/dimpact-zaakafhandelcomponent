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
