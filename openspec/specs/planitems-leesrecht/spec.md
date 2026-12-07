# planitems-leesrecht Specification

## Purpose

Ensures that the plan items of a zaak, the tasks and actions that a user can start for it, are only shown to a user
who may read that zaak, also when the request does not come from the zaak screen.

## Requirements

### Requirement: Only a user who may read a zaak can list its plan items

The system SHALL answer a request for the human task plan items or the user event listener plan items of a zaak with
a 403 response, and return no plan items, when the requesting user may not read that zaak. A user who may read the
zaak SHALL get its plan items as before.

#### Scenario: A user who may not read the zaak lists its human task plan items
- **GIVEN** a zaak of a zaaktype for which the user has no read role, and no zaakspecifieke autorisatie for that zaak
- **WHEN** the user requests the human task plan items of that zaak through the REST API
- **THEN** the system answers 403 and returns no plan items

#### Scenario: A user who may not read the zaak lists its user event listener plan items
- **GIVEN** a zaak of a zaaktype for which the user has no read role, and no zaakspecifieke autorisatie for that zaak
- **WHEN** the user requests the user event listener plan items of that zaak through the REST API
- **THEN** the system answers 403 and returns no plan items

#### Scenario: A behandelaar lists the plan items of a zaak
- **GIVEN** a zaak of a CMMN zaaktype for which the user has the role behandelaar
- **WHEN** the user requests the human task plan items and the user event listener plan items of that zaak
- **THEN** the system returns the active human task plan items and the user event listener plan items of that zaak

### Requirement: Only a user who may read a zaak can read one of its plan items

The system SHALL answer a request for a single human task plan item with a 403 response, and return nothing of the
plan item, when the requesting user may not read the zaak that the plan item belongs to.

#### Scenario: A user who may not read the zaak reads one of its plan items
- **GIVEN** an open human task plan item of a zaak that the user may not read
- **WHEN** the user requests that plan item by its id through the REST API
- **THEN** the system answers 403 and returns nothing of the plan item

#### Scenario: A behandelaar reads a plan item to start a task
- **GIVEN** an open human task plan item of a zaak for which the user has the role behandelaar
- **WHEN** the user requests that plan item by its id
- **THEN** the system returns the plan item with its form settings
