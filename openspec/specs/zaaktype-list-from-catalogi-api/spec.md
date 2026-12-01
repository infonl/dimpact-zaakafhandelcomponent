# zaaktype-list-from-catalogi-api Specification

## Purpose
Defines which zaaktypes ZAC asks the Catalogi API (Open Zaak) for, per use, so that Open Zaak and not ZAC filters
the zaaktypes on publicatiestatus and geldigheid, and how ZAC caches these lists.

## Requirements

### Requirement: ZAC asks the Catalogi API for definitieve zaaktypes only

Every zaaktype list request of ZAC to the Catalogi API SHALL send `status=definitief`. ZAC SHALL NOT filter the
zaaktypes of such a list on their `concept` field itself.

#### Scenario: The list request names the publicatiestatus
- **WHEN** ZAC lists the zaaktypes of the default catalogus
- **THEN** each page request to `/zaaktypen` has the query parameter `status=definitief`

#### Scenario: A concept zaaktype is not offered
- **GIVEN** a concept zaaktype and a definitief zaaktype in the default catalogus, both valid today, that the user
  may start and whose configuration is valid
- **WHEN** the user lists the zaaktypes for zaak creation
- **THEN** only the definitief zaaktype is in the list

### Requirement: The screens that need today's zaaktypes ask Open Zaak for them

Zaak aanmaken, zaak koppelen and the inrichtingscheck SHALL read the zaaktypes of the default catalogus with
`datumGeldigheid` set to the current date of ZAC, and SHALL NOT filter them on geldigheid themselves. Which
versions are valid today is decided by Open Zaak.

#### Scenario: Zaak aanmaken asks for the zaaktypes that are valid today
- **WHEN** the user lists the zaaktypes for zaak creation
- **THEN** ZAC lists the zaaktypes of the default catalogus with `datumGeldigheid` set to today

#### Scenario: An expired version is not offered for zaak creation
- **GIVEN** a zaaktype with an old version whose einde geldigheid has passed and a new version that is valid today
- **WHEN** the user lists the zaaktypes for zaak creation
- **THEN** only the new version is in the list

#### Scenario: The settings of an expired version are not read
- **GIVEN** a zaaktype version whose einde geldigheid has passed
- **WHEN** the user reads the zaak creation settings of that version
- **THEN** the response is `404 Not Found`

#### Scenario: Zaak koppelen offers only the versions that are valid today
- **GIVEN** a zaaktype with an expired version and a version that is valid today, which the user may search
- **WHEN** the user lists the zaaktypes to create a linked zaak of
- **THEN** only the version that is valid today is in the list

#### Scenario: The inrichtingscheck checks only the versions that are valid today
- **GIVEN** a zaaktype with an expired version and a version that is valid today
- **WHEN** a beheerder requests the inrichtingscheck list
- **THEN** only the version that is valid today is checked and counted in `totaal`

#### Scenario: A version that starts tomorrow is not offered yet
- **GIVEN** a zaaktype version whose begin geldigheid is tomorrow
- **WHEN** the user lists the zaaktypes for zaak creation
- **THEN** that version is not in the list

### Requirement: The other uses keep all definitieve versions

The beheer of the zaakafhandelparameters, the e-mails about the due dates of zaken and the cache refresh SHALL read
all definitieve versions of the zaaktypes of the default catalogus, without a `datumGeldigheid`, as before.

#### Scenario: The beheer screen lists an expired version
- **GIVEN** a zaaktype version whose einde geldigheid has passed
- **WHEN** a beheerder lists the zaakafhandelparameters
- **THEN** the expired version is in the list, with `isNuGeldig` false

#### Scenario: Due date e-mails cover the zaken of an expired version
- **GIVEN** an open zaak of a zaaktype version whose einde geldigheid has passed, and a zaakafhandelparameters
  setting with a warning window for the einddatum gepland
- **WHEN** the due date e-mail job runs and the einddatum gepland of the zaak is within the window
- **THEN** the job sends the e-mail for that zaak, as before

### Requirement: ZAC's own geldigheid check agrees with Open Zaak

Where ZAC still decides itself whether a single zaaktype is valid today, such as the `isNuGeldig` flag in REST
responses and the beheer filter on it, it SHALL apply the same date rule as the `datumGeldigheid` filter of Open
Zaak, so that a version that Open Zaak lists as valid today is also shown as valid.

#### Scenario: A version that Open Zaak lists today is shown as valid
- **GIVEN** a zaaktype version that Open Zaak returns for `datumGeldigheid` today
- **WHEN** a beheerder lists the zaakafhandelparameters
- **THEN** that version has `isNuGeldig` true

#### Scenario: A version that Open Zaak does not list today is shown as not valid
- **GIVEN** a zaaktype version that Open Zaak does not return for `datumGeldigheid` today
- **WHEN** a beheerder lists the zaakafhandelparameters
- **THEN** that version has `isNuGeldig` false

### Requirement: A cached zaaktype list belongs to one catalogus and one geldigheid date

ZAC SHALL cache each zaaktype list per catalogus and per geldigheid date, with a separate entry for the list of
all versions. A list for one date SHALL NOT answer a request for another date or for all versions.

#### Scenario: The date changes while the list of yesterday is cached
- **GIVEN** the list of zaaktypes valid yesterday is cached
- **WHEN** the user lists the zaaktypes for zaak creation today
- **THEN** ZAC requests the list of today from Open Zaak
- **AND** a version whose einde geldigheid was yesterday is not offered

#### Scenario: The list of today does not answer a request for all versions
- **GIVEN** only the list of zaaktypes valid today is cached
- **WHEN** a beheerder lists the zaakafhandelparameters
- **THEN** ZAC requests the list of all versions from Open Zaak

#### Scenario: A second request on the same day is answered from the cache
- **GIVEN** the list of zaaktypes valid today is cached
- **WHEN** the user lists the zaaktypes for zaak creation again on the same day
- **THEN** ZAC sends no zaaktype list request to Open Zaak

#### Scenario: A zaaktype notification removes every cached list
- **GIVEN** the list of all versions and the list of today are cached
- **WHEN** ZAC receives a notification that a zaaktype was created, updated or deleted
- **THEN** both lists are removed from the cache
