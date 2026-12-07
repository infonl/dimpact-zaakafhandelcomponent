# zaaktype-process-binding Specification

## Purpose

Defines how ZAC starts, terminates, and cleans up the process of a zaak in the engine (CMMN or BPMN) that the
zaaktype configuration is bound to, so that the callers of these operations behave the same for both engines.

## Requirements

### Requirement: A zaaktype configuration is bound to at most one engine

The system SHALL bind each zaaktype configuration to at most one process engine, together with the definition
key in that engine: the case definition for CMMN, the process definition key for BPMN. A bound configuration SHALL
change its engine or its definition key only while no zaak of its zaaktype version exists; once a zaak of its
zaaktype version exists, it SHALL keep both. A new or changed binding to a BPMN process definition SHALL be
rejected when that process definition has no active version. A BPMN-bound configuration SHALL have no CMMN
extension, and a CMMN-bound configuration SHALL hold only the plan item settings of its case definition. The REST
resource SHALL expose the binding as one `processDefinition` that names the engine and the definition key.

#### Scenario: Existing configurations keep their engine
- **GIVEN** a CMMN configuration with case definition `C` and a BPMN configuration with process definition key
  `K`, both stored before this change
- **WHEN** the database migrations of this change have run
- **THEN** the first configuration is bound to CMMN with key `C`, and the second is bound to BPMN with key `K`

#### Scenario: A configuration without zaken can change its definition
- **GIVEN** a configuration bound to an engine with definition key `K1`, and no zaak of its zaaktype version
- **WHEN** a beheerder saves it with definition key `K2` of the same engine
- **THEN** the configuration is bound to that engine with key `K2`, and the next zaak of the zaaktype version starts
  definition `K2`

#### Scenario: A configuration without zaken can change its engine
- **GIVEN** a configuration bound to one engine, and no zaak of its zaaktype version
- **WHEN** a beheerder saves it with a process definition of the other engine
- **THEN** the configuration is bound to the other engine with that definition key, and the next zaak of the zaaktype
  version starts that process definition

#### Scenario: A configuration with a zaak keeps its definition
- **GIVEN** a configuration bound to an engine with definition key `K1`, and a zaak of its zaaktype version
- **WHEN** a beheerder saves it with definition key `K2` of the same engine
- **THEN** the save is rejected with a validation error that says the zaaktype version already has zaken, and the
  configuration keeps key `K1`

#### Scenario: A configuration with a zaak keeps its engine
- **GIVEN** a configuration bound to one engine, and a zaak of its zaaktype version
- **WHEN** a beheerder saves it with a process definition of the other engine
- **THEN** the save is rejected with a validation error that says the zaaktype version already has zaken, and the
  configuration keeps its binding

#### Scenario: A BPMN process definition without an active version is rejected
- **GIVEN** a configuration without a binding, or with a binding and no zaak of its zaaktype version
- **WHEN** a beheerder saves it with a BPMN process definition key that has no active version, because the process
  definition was deleted or suspended
- **THEN** the save is rejected with a validation error that says the BPMN process definition cannot be found, and
  the configuration keeps its binding, so that no zaak is created whose process cannot start

#### Scenario: A new zaaktype version can get another process
- **GIVEN** a zaaktype version bound to an engine with key `K1` that has zaken, and a newly published version of that
  zaaktype, which takes over that binding
- **WHEN** a beheerder saves the configuration of the new version with another process definition, of either engine,
  before its first zaak exists
- **THEN** new zaken of the new version start the chosen process definition, and the zaken of the previous version
  keep the process definition they started with

#### Scenario: A BPMN binding has no CMMN extension
- **GIVEN** an unbound configuration, or a CMMN configuration without zaken, with a CMMN extension
- **WHEN** a beheerder binds it to BPMN
- **THEN** the CMMN extension and its plan item settings are removed

#### Scenario: A CMMN binding holds only the plan item settings of its case definition
- **GIVEN** a CMMN configuration with case definition `C1` and its plan item settings, and no zaak of its zaaktype
  version
- **WHEN** a beheerder saves it with case definition `C2` and the plan item settings of `C2`
- **THEN** the configuration holds the plan item settings of `C2` and none of `C1`

#### Scenario: A change of case definition clears the settings of the previous one
- **GIVEN** a CMMN configuration with case definition `C1` and its plan item settings, and no zaak of its zaaktype
  version
- **WHEN** a beheerder saves it with case definition `C2` and no plan item settings, or with the plan item settings
  of `C1`
- **THEN** the configuration holds no plan item settings of `C1`

#### Scenario: A CMMN binding has a setting for every user event listener
- **GIVEN** a BPMN configuration, and no zaak of its zaaktype version
- **WHEN** a beheerder binds it to a CMMN case definition with user event listeners, and the save sends no plan item
  settings
- **THEN** the configuration holds a setting without toelichting for each user event listener of that case
  definition, and the actions of a new zaak of the zaaktype version can be listed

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

### Requirement: A zaak terminates in the engine its zaaktype is bound to

When a user terminates a zaak, the system SHALL terminate the process of that zaak in the engine that its
zaaktype configuration is bound to.

#### Scenario: BPMN zaak is terminated
- **WHEN** a user terminates a zaak of a zaaktype that is bound to BPMN
- **THEN** the BPMN process instance of that zaak no longer runs

### Requirement: Deleting a zaak cleans up its process in either engine

When ZAC receives a notification that a zaak was deleted, the system SHALL delete the CMMN case or the BPMN
process instance of that zaak, and the variables that ZAC holds for it. The cleanup SHALL succeed when the
zaak has no process in one or both engines.

#### Scenario: BPMN process is deleted with its zaak
- **GIVEN** a zaak with a running BPMN process instance
- **WHEN** ZAC receives the zaak-delete notification for that zaak
- **THEN** the BPMN process instance and its history no longer exist

#### Scenario: Zaak without a process
- **GIVEN** a zaak with neither a CMMN case nor a BPMN process instance
- **WHEN** ZAC receives the zaak-delete notification for that zaak
- **THEN** the notification is acknowledged without an error

### Requirement: Productaanvraag intake selects one configuration

When ZAC handles a productaanvraag, the system SHALL select the current configuration of the zaaktype whose
productaanvraagtype matches, whatever engine it is bound to, and SHALL create the zaak in that engine. The
system SHALL ignore a matching configuration that is not bound to an engine, and SHALL log a warning for it.
When no bound configuration matches, the system SHALL register the productaanvraag in the inbox. When more
than one bound configuration matches (data stored before the uniqueness check), the system SHALL use the most
recently created one and SHALL log a warning.

#### Scenario: Productaanvraag for a BPMN zaaktype
- **GIVEN** a BPMN zaaktype configuration with productaanvraagtype `P`
- **WHEN** ZAC receives a productaanvraag of type `P`
- **THEN** a zaak is created and a BPMN process is started for it

#### Scenario: No configuration for the productaanvraagtype
- **WHEN** ZAC receives a productaanvraag whose type matches no configuration
- **THEN** no zaak is created and the productaanvraag is registered in the inbox

#### Scenario: Only an unbound configuration for the productaanvraagtype
- **GIVEN** a CMMN zaaktype configuration with productaanvraagtype `P` and no case definition
- **WHEN** ZAC receives a productaanvraag of type `P`
- **THEN** no zaak is created, the productaanvraag is registered in the inbox, and a warning is logged

### Requirement: ZAC sends the automatic confirmation of receipt for both engines

When ZAC creates a zaak from a productaanvraag, the system SHALL send the automatic confirmation of receipt when the
confirmation email parameters of the zaaktype configuration enable it, whatever engine the configuration is bound
to. The system SHALL use the template, the sender and the reply-to that these parameters set. It SHALL send the
confirmation to the email address of the productaanvraag itself, or else to the email address of the initiator. The
system SHALL record on the zaak that the confirmation was sent. For a zaak of a BPMN zaaktype, the system SHALL send
the confirmation only after it has started the process and has marked the productaanvraag as handled. A BPMN process
MAY also send a confirmation email itself, with the template and sender that its process definition sets. The
system SHALL NOT send the automatic confirmation when the parameters do not enable it, or when it finds no email
address. In both cases it SHALL still create the zaak and start its case or process.

#### Scenario: Productaanvraag for a CMMN zaaktype with an enabled confirmation email
- **GIVEN** a CMMN zaaktype configuration with productaanvraagtype `P` and an enabled confirmation email
- **WHEN** ZAC receives a productaanvraag of type `P` whose initiator has an email address
- **THEN** ZAC sends the confirmation of receipt to that address

#### Scenario: Productaanvraag for a BPMN zaaktype with an enabled confirmation email
- **GIVEN** a BPMN zaaktype configuration with productaanvraagtype `P` and an enabled confirmation email with
  template `T` and sender `S`
- **WHEN** ZAC receives a productaanvraag of type `P` whose initiator has an email address
- **THEN** a zaak is created and a BPMN process is started for it
- **AND** ZAC sends one confirmation of receipt with template `T` from sender `S` to that address
- **AND** the zaak shows that the confirmation of receipt was sent

#### Scenario: Productaanvraag for a BPMN zaaktype
- **GIVEN** a BPMN zaaktype configuration with productaanvraagtype `P`, a disabled confirmation email, and a
  process definition without a confirmation email task
- **WHEN** ZAC receives a productaanvraag of type `P` whose initiator has an email address
- **THEN** a zaak is created and a BPMN process is started for it, and no confirmation email is sent

#### Scenario: Productaanvraag for a BPMN zaaktype without an email address
- **GIVEN** a BPMN zaaktype configuration with productaanvraagtype `P` and an enabled confirmation email
- **WHEN** ZAC receives a productaanvraag of type `P` that has no email address, and whose initiator has none
- **THEN** a zaak is created and a BPMN process is started for it, and no confirmation email is sent

#### Scenario: A BPMN process still sends its own confirmation email
- **GIVEN** a BPMN zaaktype configuration with a disabled confirmation email and a process definition with a
  confirmation email task
- **WHEN** ZAC creates a zaak of that zaaktype from a productaanvraag
- **THEN** the process task sends its confirmation email, as before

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
