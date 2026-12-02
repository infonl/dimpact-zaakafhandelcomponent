## MODIFIED Requirements

### Requirement: Zaaktypes are fetched with paging
The refresh SHALL fetch all zaaktypes of the default catalogus from the ZTC API, following every page of the
result, and SHALL fill both the cache of the zaaktype list per catalogus (`uriToZaakTypeListCache`) and the cache
of zaaktypes per UUID (`uuidToZaakTypeCache`). The refresh SHALL also fetch, with paging, the zaaktypes of the
default catalogus that are valid today (`datumGeldigheid` set to today) and SHALL cache that list for today. The
system SHALL log how many zaaktypes it cached.

#### Scenario: Zaaktypes spread over several pages
- **WHEN** the zaaktypes of the default catalogus are spread over several pages of the ZTC API
- **THEN** the zaaktype list of the catalogus in the cache contains the zaaktypes of all pages
- **AND** reading any of these zaaktypes by UUID is answered from the cache, without a request to the ZTC

#### Scenario: The list of today is ready after a refresh
- **GIVEN** a refresh has run today
- **WHEN** the user lists the zaaktypes for zaak creation
- **THEN** ZAC sends no zaaktype list request to the ZTC

#### Scenario: Related types are refreshed for all versions
- **GIVEN** a zaaktype version whose einde geldigheid has passed
- **WHEN** the refresh runs
- **THEN** the statustypen, resultaattypen and other related types of that version are cached, as before
