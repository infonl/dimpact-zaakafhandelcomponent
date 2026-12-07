## ADDED Requirements

### Requirement: One save of the edit screen stores the configuration once

The edit screen of a zaaktype configuration SHALL send one store request per save, also when the beheerder clicks
Opslaan more than once before the first request is answered. Opslaan SHALL be unavailable from the first click
until that request is answered, and available again afterwards, whether the request succeeded or failed.

#### Scenario: A beheerder double-clicks Opslaan
- **GIVEN** a valid zaaktype configuration on the edit screen
- **WHEN** the beheerder double-clicks Opslaan
- **THEN** the screen sends one store request for the configuration

#### Scenario: A failed save can be retried
- **GIVEN** a valid zaaktype configuration on the edit screen, and a store request that fails
- **WHEN** the failure has been shown
- **THEN** Opslaan is available again, and a click on it sends a new store request
