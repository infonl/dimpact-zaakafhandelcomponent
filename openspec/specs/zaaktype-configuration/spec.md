# zaaktype-configuration Specification

## Purpose

Defines how ZAC stores, validates, versions, and applies the configuration of a zaaktype version
(the zaakafhandelparameters), so that CMMN and BPMN zaaktypen behave the same wherever the setting does not
describe the process engine itself.

## Requirements

### Requirement: The configuration REST contract stays unchanged

The system SHALL keep the paths, HTTP verbs, path keys, request payloads, and response payloads of
`/zaakafhandelparameters` and `/zaaktype-bpmn-configuration` exactly as they were before this change, except the
response of the list `GET /zaakafhandelparameters`, which the requirement "The configuration list carries only what
the list page shows" defines. The generated OpenAPI specification SHALL NOT change, except that `defaultGroepId` of
`RestZaaktypeConfiguration` is required and must not be blank, except the list item type of
`GET /zaakafhandelparameters`, except the value `ZAAKTYPE_CONFIGURATIES` of `ScreenEventType`, and except the new
schema `FixedScreenEventResourceId` with the value `zaaktype-configuraties`.

#### Scenario: OpenAPI specification is unchanged apart from the required default groep
- **WHEN** the OpenAPI specification is generated from the changed backend
- **THEN** it is identical to the specification that was generated before the change, except that
  `RestZaaktypeConfiguration` lists `defaultGroepId` as required, that `GET /zaakafhandelparameters` returns
  a list of `RestZaaktypeConfigurationOverzicht`, that `ScreenEventType` has the value `ZAAKTYPE_CONFIGURATIES`,
  and that the new schema `FixedScreenEventResourceId` has the value `zaaktype-configuraties`

#### Scenario: Shared fields round-trip through both resources
- **GIVEN** a BPMN zaaktype configuration that was stored through `POST /zaaktype-bpmn-configuration`
- **WHEN** a client reads it through `GET /zaakafhandelparameters/{zaaktypeUuid}` and through
  `GET /zaaktype-bpmn-configuration/{processDefinitionKey}`
- **THEN** both responses contain the same values for groep, default behandelaar, productaanvraagtype,
  SmartDocuments toggle, betrokkene koppelingen, BRP doelbindingen, niet-ontvankelijk resultaattype, and
  zaakbeeindig parameters

### Requirement: A BPMN update preserves settings that its payload does not carry

When the system stores a BPMN zaaktype configuration through `POST /zaaktype-bpmn-configuration`, the system
SHALL keep the stored values of every engine-agnostic setting that the BPMN payload does not contain. These
are the deadline warning windows, the confirmation email parameters, the zaakafzenders, and the mailtemplate
koppelingen.

#### Scenario: Deadline warning windows survive a BPMN update
- **GIVEN** a stored BPMN zaaktype configuration with an einddatum-gepland warning window of 3 days
- **WHEN** a beheerder changes its groep through `POST /zaaktype-bpmn-configuration`
- **THEN** the stored configuration has the new groep and still has a warning window of 3 days

### Requirement: Both engines are validated the same way

The system SHALL apply the same validation rules to the engine-agnostic settings of a CMMN configuration and
of a BPMN configuration. It SHALL reject an invalid configuration with a validation error and store nothing.
An update for a zaaktype UUID that already has a configuration SHALL update that configuration and SHALL NOT
create a second one.

A configuration that the REST resource accepts but that breaks a constraint of the stored configuration or of any
of its parts SHALL be rejected, and the system SHALL store nothing of it. This applies to every part of the
configuration, whichever part breaks the constraint.

#### Scenario: BPMN configuration without groep is rejected
- **WHEN** a beheerder stores a BPMN zaaktype configuration without a groep
- **THEN** the request fails with a validation error and no configuration is stored

#### Scenario: CMMN configuration without groep is rejected
- **GIVEN** a CMMN zaaktype with a stored configuration
- **WHEN** a beheerder stores a configuration for it without a default groep
- **THEN** the request fails with a validation error on the default groep and the stored configuration keeps its
  default groep

#### Scenario: CMMN configuration with a zaakafzender without e-mail address is rejected
- **GIVEN** a CMMN zaaktype with a stored configuration
- **WHEN** a beheerder stores a configuration for it with a zaakafzender whose e-mail address is blank
- **THEN** the request fails with a validation error on the zaakafzender e-mail address and the stored
  configuration is unchanged

#### Scenario: Update with an unknown id does not create a duplicate
- **GIVEN** a stored configuration for zaaktype UUID `U`
- **WHEN** a beheerder stores a configuration for `U` with an id that does not exist
- **THEN** the existing configuration for `U` is updated and `U` still has exactly one configuration

### Requirement: A productaanvraagtype belongs to at most one zaaktype

The system SHALL reject storing a configuration whose productaanvraagtype is already used by the current
configuration of a zaaktype with a different omschrijving, whatever engine either configuration uses.
Versions of the same zaaktype, which share the omschrijving, SHALL be allowed to share a
productaanvraagtype.

#### Scenario: Productaanvraagtype in use by a CMMN zaaktype blocks a BPMN zaaktype
- **GIVEN** a CMMN zaaktype "Melding" whose current configuration uses productaanvraagtype `P`
- **WHEN** a beheerder stores a BPMN configuration for zaaktype "Vergunning" with productaanvraagtype `P`
- **THEN** the request fails with error code `ERROR_CODE_PRODUCTAANVRAAGTYPE_ALREADY_IN_USE`

#### Scenario: New version of a BPMN zaaktype keeps its productaanvraagtype
- **GIVEN** a BPMN zaaktype "Vergunning" whose current configuration uses productaanvraagtype `P`
- **WHEN** a beheerder stores the configuration of a new version of "Vergunning" with productaanvraagtype `P`
- **THEN** the configuration is stored

### Requirement: A new zaaktype version inherits the configuration of its predecessor

When ZAC receives a notification that a zaaktype version was published, and that version has no
configuration yet, the system SHALL create its configuration from the most recently created configuration of a
zaaktype with the same omschrijving. It SHALL copy every engine-agnostic setting and the process binding, for
CMMN and BPMN alike. For a CMMN zaaktype it SHALL also copy the CMMN extension. When no configuration with
that omschrijving exists, the system SHALL create nothing.

#### Scenario: Engine-agnostic settings are copied for both engines
- **GIVEN** a CMMN or a BPMN configuration for version 1 of zaaktype "Melding", with groep, default
  behandelaar, productaanvraagtype, SmartDocuments toggle and template mappings, betrokkene koppelingen, BRP
  doelbindingen, deadline warning windows, confirmation email parameters, zaakafzenders, and mailtemplate
  koppelingen
- **WHEN** ZAC receives the notification for version 2 of "Melding"
- **THEN** the configuration of version 2 has the same values for all of these settings and is bound to the
  same engine and definition key

#### Scenario: Zaaktype without a previous configuration
- **WHEN** ZAC receives the notification for a zaaktype whose omschrijving has no configuration
- **THEN** no configuration is created and the notification is acknowledged

#### Scenario: Notification for an older version does not overwrite a newer one
- **GIVEN** configurations for version 1 and version 2 of "Melding"
- **WHEN** ZAC receives a second notification for version 1
- **THEN** the configuration of version 2 is unchanged

### Requirement: Resultaattype references follow the omschrijving

The system SHALL identify the resultaattype of the niet-ontvankelijk setting and of every zaakbeeindig
parameter by its omschrijving within the zaaktype version that the configuration belongs to, and SHALL NOT
store its UUID. When a new version inherits a configuration, a reference whose omschrijving does not exist in
the new version SHALL be dropped. When the zaaktype version of a configuration has no resultaattype with the
stored omschrijving, the system SHALL treat the reference as absent and log a warning. The REST resources
SHALL keep exposing and accepting resultaattype UUIDs.

#### Scenario: Zaakbeeindig parameter is remapped to the new version
- **GIVEN** version 1 of "Melding" with a zaakbeeindig parameter that points at resultaattype "Toegekend"
- **WHEN** version 2 inherits the configuration and has its own resultaattype "Toegekend" with a new UUID
- **THEN** the configuration of version 2 returns the UUID of the "Toegekend" resultaattype of version 2

#### Scenario: Unknown omschrijving is dropped
- **GIVEN** version 1 of "Melding" with a zaakbeeindig parameter that points at resultaattype "Ingetrokken"
- **WHEN** version 2 inherits the configuration and has no resultaattype "Ingetrokken"
- **THEN** the configuration of version 2 has no zaakbeeindig parameter for that reden

#### Scenario: A stored resultaattype UUID becomes an omschrijving
- **WHEN** a beheerder stores a configuration with a zaakbeeindig parameter for the resultaattype with UUID `R`
  and omschrijving "Toegekend"
- **THEN** the configuration stores the omschrijving "Toegekend" and not `R`, and the REST resources return `R`

#### Scenario: Unresolvable omschrijving is left out
- **GIVEN** a configuration whose niet-ontvankelijk omschrijving no resultaattype of its zaaktype version has
- **WHEN** a client reads the configuration through the REST resources
- **THEN** the response has no niet-ontvankelijk resultaattype, and a warning is logged

### Requirement: Engine-agnostic settings apply to BPMN zaken

The system SHALL apply these settings to a zaak of a BPMN zaaktype in the same way as to a zaak of a CMMN
zaaktype: the BRP doelbindingen and the deadline warning windows.

#### Scenario: BRP query of a BPMN zaak uses its doelbinding
- **GIVEN** a BPMN zaaktype configuration with BRP zoek-doelbinding `D`
- **WHEN** a user searches BRP personen in the context of a zaak of that zaaktype
- **THEN** the BRP request uses doelbinding `D` and not the default from the environment

#### Scenario: BPMN zaak gets a deadline warning
- **GIVEN** a BPMN zaaktype configuration with a uiterlijke-einddatum-afdoening warning window of 2 days
- **WHEN** a zaak of that zaaktype is 1 day from its uiterlijke einddatum afdoening
- **THEN** the zaak is listed by the zaak warnings endpoint and its due-date signalering is sent

### Requirement: One answer for the configuration of a zaaktype

The system SHALL use the same configuration of a zaaktype UUID to decide whether the zaaktype can be used to
create a zaak, to report the zaaktype in the health check, to render the zaaktype, and to create the zaak. A
configuration SHALL be valid for zaak creation when it has a groep and a process binding with a definition
key. A CMMN configuration SHALL also have a niet-ontvankelijk resultaattype.

#### Scenario: Configuration without a process binding is not offered
- **GIVEN** a configuration for zaaktype UUID `U` without a process binding
- **WHEN** a user lists the zaaktypen for zaak creation
- **THEN** `U` is not in the list, and the health check reports `U` as not valid

### Requirement: The configuration list carries only what the list page shows

`GET /zaakafhandelparameters` SHALL return one item for each zaaktype of the default catalogus, with only the
fields that the Zaakafhandelparameters page shows, filters and sorts on: the `uuid`, `identificatie`,
`omschrijving`, `doel`, `isNuGeldig`, `beginGeldigheid` and `eindeGeldigheid` of the zaaktype, the `key` and
`naam` of the process definition that the configuration is bound to, the `creatiedatum` of the configuration, and
whether the configuration `isValide` for zaak creation. A zaaktype without a saved configuration SHALL have an
item without a process definition and without a creatiedatum, and SHALL NOT be valid. The list SHALL require the
beheren right. `GET /zaakafhandelparameters/{zaaktypeUuid}` SHALL keep returning the complete configuration.

#### Scenario: A list item has only the fields of the page
- **GIVEN** a zaaktype `U` with a saved CMMN configuration with groep, SmartDocuments and BRP doelbindingen
- **WHEN** a beheerder lists the zaaktype configurations
- **THEN** the item for `U` has the zaaktype fields, the key and naam of its process definition, its creatiedatum
  and `isValide`
- **AND** it has no other settings, such as the default groep, the SmartDocuments toggle, the betrokkene
  koppelingen or the BRP doelbindingen

#### Scenario: A zaaktype without a saved configuration is listed as not valid
- **GIVEN** a zaaktype `U` without a saved configuration
- **WHEN** a beheerder lists the zaaktype configurations
- **THEN** the item for `U` has no process definition and no creatiedatum, and is not valid

#### Scenario: The list and the health check agree on validity
- **GIVEN** a configuration for zaaktype `U` without a process binding
- **WHEN** a beheerder lists the zaaktype configurations
- **THEN** the item for `U` is not valid, as the health check reports for `U`

#### Scenario: Reading one configuration still returns everything
- **GIVEN** a zaaktype `U` with a saved configuration
- **WHEN** a beheerder reads `GET /zaakafhandelparameters/U`
- **THEN** the response contains the complete configuration, as before this change

#### Scenario: Listing requires the beheren right
- **GIVEN** a user without the beheren right
- **WHEN** the user lists the zaaktype configurations
- **THEN** the request is refused

#### Scenario: The page shows the same rows
- **GIVEN** a beheerder who filters the Zaakafhandelparameters page on zaaktype, procesmodel, valide, geldig and
  begin and einde geldigheid
- **WHEN** the page shows the list
- **THEN** it shows the same rows, in the same order, as before this change, and each row links to the edit page of
  its zaaktype

### Requirement: The list page shows the configurations as they are now

The Zaakafhandelparameters page SHALL read its list each time a beheerder opens the page. While the page is open,
it SHALL read its list again when it receives the `ZAAKTYPE_CONFIGURATIES` screen event, so that it shows a zaaktype
version for which ZAC created a configuration in the meantime. The page SHALL NOT read its list again because its
browser tab or window gets the focus. While the list is read again, the page SHALL keep showing the rows it read
before.

#### Scenario: A new zaaktype version shows when the beheerder opens the list again
- **GIVEN** a beheerder who opened the Zaakafhandelparameters page
- **AND** a new version of a zaaktype was published in Open Zaak afterwards, and ZAC created its configuration
- **WHEN** the beheerder opens the page again
- **THEN** the page shows the new version with the procesmodel it took over, and its row links to the edit page of
  the new version

#### Scenario: A new zaaktype version shows while the page is open
- **GIVEN** a beheerder with the Zaakafhandelparameters page open
- **WHEN** a new version of a zaaktype is published in Open Zaak, and ZAC creates its configuration and sends the
  `ZAAKTYPE_CONFIGURATIES` screen event
- **THEN** the page shows the new version with the procesmodel it took over, without a reload

#### Scenario: The page does not read its list again on focus
- **GIVEN** a beheerder with the Zaakafhandelparameters page open
- **WHEN** the beheerder comes back to its browser tab or window
- **THEN** the page does not read its list again

### Requirement: ZAC signals a handled zaaktype notification to the open list page

After ZAC has handled a `create` or `update` notification about a zaaktype, it SHALL send the screen event
`ZAAKTYPE_CONFIGURATIES` with opcode `UPDATED` and id `zaaktype-configuraties`. ZAC SHALL send it only after the
configuration change of that notification is committed. ZAC SHALL NOT send it for a `destroy` notification about a
zaaktype, nor when handling the notification fails.

#### Scenario: A published zaaktype version is signalled after its configuration is stored
- **GIVEN** a zaaktype with a configuration in ZAC
- **WHEN** ZAC handles the `update` notification about a new, published version of that zaaktype
- **THEN** ZAC creates the configuration of the new version
- **AND** ZAC sends the `ZAAKTYPE_CONFIGURATIES` screen event after that configuration is committed

#### Scenario: A deleted zaaktype version is not signalled
- **WHEN** ZAC handles a `destroy` notification about a zaaktype
- **THEN** ZAC does not send the `ZAAKTYPE_CONFIGURATIES` screen event

#### Scenario: A failed notification is not signalled
- **GIVEN** an `update` notification about a zaaktype that ZAC cannot read from Open Zaak
- **WHEN** ZAC handles the notification
- **THEN** ZAC does not send the `ZAAKTYPE_CONFIGURATIES` screen event

### Requirement: A changed mail template is used at once and a rolled-back one is not retained

When a beheerder changes a mail template, the ZAC instance that stores the change SHALL clear its cached
configuration of each zaaktype that links that template when the change is stored, and only those, at once. It SHALL
clear them again after that transaction has completed, whether it commits or rolls back, including a read that is
still loading at that moment.
Clearing the zaaktype configuration cache by hand on the admin page SHALL invalidate it at once.

#### Scenario: A changed mail template is used at once
- **GIVEN** a zaak whose zaaktype configuration links a mail to a mail template, and whose configuration is cached
- **WHEN** a beheerder changes the onderwerp of that mail template
- **THEN** the next request for the mail template of that zaak returns the changed onderwerp

#### Scenario: A read during the save does not keep the previous mail template
- **GIVEN** a mail template change whose transaction has not committed yet
- **WHEN** another request reads the configuration of a zaaktype that links the template before the commit, and so
  caches the previous template
- **THEN** that cached configuration is cleared after the commit, and the next read returns the changed template

#### Scenario: A rolled-back mail template change is not retained
- **GIVEN** a transaction that changes a mail template and then rolls back
- **WHEN** a configuration that links the template was read inside that transaction, and so cached with the
  uncommitted template
- **THEN** that cached configuration is cleared after the rollback, and the next read returns the committed template
- **AND** a request that read the configuration before the rollback MAY have received the uncommitted template

#### Scenario: Clearing the cache by hand
- **WHEN** a beheerder clears the zaaktype configuration cache on the admin page
- **THEN** every cached configuration is invalidated at once, and no second clear is scheduled for after a transaction
- **AND** a configuration that is still loading at that moment MAY be cached after the clear

#### Scenario: Deleting a mail template leaves the cache alone
- **GIVEN** a mail template that no zaaktype configuration links
- **WHEN** a beheerder deletes it
- **THEN** no cached zaaktype configuration is cleared, because no committed koppeling links that template
- **AND** another ZAC instance that cached the template before its last koppeling was removed MAY still return it
  until its cache entry expires or the cache is cleared by hand on it

#### Scenario: A koppeling stored during the change is not covered
- **GIVEN** a mail template change whose transaction has not committed yet
- **WHEN** another transaction links the template to another zaaktype at the same moment, by a beheerder or by the
  notification of a new zaaktype version
- **THEN** that zaaktype MAY keep the previous template until its cache entry expires or the cache is cleared by hand

#### Scenario: Another ZAC instance keeps its cache
- **GIVEN** more than one ZAC instance, each with the configuration of a zaaktype that links a mail template cached
- **WHEN** a beheerder changes that mail template on one instance
- **THEN** only that instance clears its cache; the others MAY return the previous template until their cache entry
  expires or the cache is cleared by hand on them

### Requirement: A beheerder sets the mail settings of a BPMN zaaktype

The admin screen SHALL show the mail step for a zaaktype configuration that is bound to a BPMN process definition.
In that step the beheerder SHALL be able to set the zaakafzenders, the mailtemplate koppelingen, and the automatic
confirmation of receipt with its template, sender and reply-to. The screen SHALL NOT show the intake and afronden
mail options for a BPMN process definition, because they belong to CMMN user event listeners.

#### Scenario: BPMN zaaktype shows the mail step
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder opens its configuration
- **THEN** the screen shows the process model, general, mail, zaak beëindiging and koppelingen steps
- **AND** the mail step shows the zaakafzenders, the mailtemplate koppelingen and the automatic confirmation of
  receipt, and no intake or afronden mail options

#### Scenario: Mail settings of a BPMN zaaktype are stored
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder adds two zaakafzenders, of which one is the default, links a mailtemplate, enables the
  automatic confirmation with a template and a sender, and saves
- **THEN** the stored configuration has these zaakafzenders, this koppeling and these confirmation email
  parameters, and the screen shows them when the beheerder opens the configuration again

### Requirement: The mail step of a BPMN zaaktype is validated as for CMMN

The screen SHALL apply the same validation to the mail step of both engines: there SHALL be one default
zaakafzender, and an enabled confirmation SHALL have a template and a sender. The screen SHALL NOT save a
configuration that fails this validation.

#### Scenario: A BPMN zaaktype without a default zaakafzender cannot be saved
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition and has no default zaakafzender
- **WHEN** a beheerder opens its configuration
- **THEN** the mail step shows an error, and the beheerder cannot save until they choose a default zaakafzender

#### Scenario: An enabled confirmation needs a template and a sender
- **GIVEN** a zaaktype whose configuration is bound to a BPMN process definition
- **WHEN** a beheerder enables the automatic confirmation of receipt without a template or without a sender
- **THEN** the mail step shows an error and the beheerder cannot save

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
