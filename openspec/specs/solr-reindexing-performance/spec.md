# solr-reindexing-performance Specification

## Purpose
Performance behavior of the Solr reindexing process — sharing lookups across zoekobjecten linked to
the same zaak and bounding conversion concurrency within a reindex page, so that reindexing scales
efficiently as the number of zaken, taken and documenten grows.

## Requirements

### Requirement: Single role list lookup per zaak during zaak reindex
When converting a single zaak to a `ZaakZoekObject` during reindexing, the system SHALL retrieve
the roles ("rollen") for that zaak from the ZGW ZRC API at most once, and derive the initiator,
group ("groep"), behandelaar, and other betrokkenen fields from that single result set instead of
issuing a separate role list call per field.

#### Scenario: Reindexing a zaak with an initiator, a group, and a behandelaar
- **WHEN** a `ZAAK` reindex converts a zaak that has an initiator role, a group role, and a
  behandelaar role
- **THEN** the ZRC "list rollen for zaak" operation is invoked exactly once for that zaak, and the
  resulting `ZaakZoekObject` still contains the correct initiator, group, and behandelaar fields

#### Scenario: Reindexing a zaak with no roles
- **WHEN** a `ZAAK` reindex converts a zaak that has no roles at all
- **THEN** the ZRC "list rollen for zaak" operation is invoked exactly once for that zaak, and the
  resulting `ZaakZoekObject` has no initiator, group, or behandelaar set

### Requirement: Bounded concurrent conversion within a reindex page
When indexing a page of object IDs during reindexing, the system SHALL convert the objects in
that page using a bounded degree of concurrency, so that a single slow or failing conversion does
not block the rest of the page's conversions.

#### Scenario: One item in a page fails to convert
- **WHEN** a reindex page contains an object whose conversion raises an error and other objects
  whose conversion succeeds
- **THEN** the successfully converted objects in that page are still added to the Solr index, and
  the failure is logged without aborting the rest of the page

#### Scenario: Concurrency stays bounded regardless of page size
- **WHEN** a reindex page contains more object IDs than the configured concurrency limit
- **THEN** the system never has more than the configured limit of conversions in flight at once
  for that page

### Requirement: Single zaak retrieval per zaak during a combined reindex
When a reindex covers `ZAAK` together with `TAAK` and/or `DOCUMENT`, the system SHALL retrieve each zaak
from the ZGW ZRC API at most once for that reindex, and SHALL reuse that retrieved zaak to reindex the
zaak's own `ZaakZoekObject` as well as its open taken and its linked documenten, instead of each taak or
document independently retrieving the same zaak again.

#### Scenario: Reindexing all object types together
- **WHEN** a combined reindex of `ZAAK`, `TAAK`, and `DOCUMENT` processes a zaak that has two open taken
  and three linked documenten
- **THEN** the ZRC "read zaak" operation is invoked exactly once for that zaak, and the zaak, its two
  taken, and its three documenten are all still correctly reindexed

#### Scenario: Reindexing zaken and taken without documenten
- **WHEN** a combined reindex of `ZAAK` and `TAAK` (without `DOCUMENT`) processes a zaak that has open
  taken
- **THEN** the ZRC "read zaak" operation is invoked exactly once for that zaak, shared between the zaak's
  own reindex and its taken's reindex

#### Scenario: Reindexing zaken and documenten without taken
- **WHEN** a combined reindex of `ZAAK` and `DOCUMENT` (without `TAAK`) processes a zaak that has linked
  documenten
- **THEN** the ZRC "read zaak" operation is invoked exactly once for that zaak, shared between the zaak's
  own reindex and its documenten's reindex

#### Scenario: Reindexing a single object type on its own
- **WHEN** `TAAK` or `DOCUMENT` is reindexed on its own, without `ZAAK` also being reindexed in the same
  run
- **THEN** the zaken of a page of taken or documenten are read together for that page, since there is no zaak-pass
  retrieval to reuse

### Requirement: Documents without a linked zaak are still found and accounted for
When a combined reindex includes `DOCUMENT`, the system SHALL still find, attempt to index, and account
for documents that have no linked zaak, in addition to reindexing the documents reachable from a zaak
during the zaak-driven pass. A document with no linked zaak SHALL still be reported as skipped, not
silently absent from the reindexed/skipped/error totals.

#### Scenario: A document has no linked zaak
- **WHEN** a combined reindex includes `DOCUMENT` and the environment contains a document that has no
  linked zaak
- **THEN** that document is still found during the reindex and counted as skipped, the same as it is
  today when `DOCUMENT` is reindexed independently

#### Scenario: A document linked to a zaak is not reindexed twice
- **WHEN** a combined reindex includes `DOCUMENT` and a document is linked to a zaak that was already
  reindexed during the zaak-driven pass
- **THEN** that document is indexed exactly once for the run, not once via the zaak-driven pass and again
  while accounting for documents without a linked zaak

### Requirement: Zaken are read together with their relations
When a reindex covers `ZAAK`, the system SHALL read each page of zaken together with their rollen, status, resultaat,
zaakobjecten, eigenschappen and zaakinformatieobjecten in one Zaken API call, instead of issuing separate calls per
zaak. The system SHALL refuse a response in which a relation that a zaak refers to is not expanded.

#### Scenario: Reindexing a page of zaken
- **WHEN** a reindex processes a page of zaken and the Zaken API returns the zaken with all their relations
- **THEN** no zaak of that page, and none of those relations, is read with a separate call

#### Scenario: A zaakspecifiek geautoriseerde zaak
- **WHEN** a reindex processes a zaak whose expanded eigenschappen mark it as zaakspecifiek geautoriseerd
- **THEN** the indexed zaak is marked as zaakspecifiek geautoriseerd

#### Scenario: A page cannot be read with its relations
- **WHEN** the Zaken API call for a page fails, or its response lacks a relation that a zaak refers to
- **THEN** the system logs this and reads the zaken of that page one by one, and the other pages are not affected

### Requirement: Shared data is read once per reindex
During one reindex the system SHALL reuse a user or group that it already read from Keycloak, and SHALL reuse a zaak
that it recently read for another taak or document. This data SHALL NOT be shared with another reindex or with the
indexing of a single changed object.

#### Scenario: Two zaken with the same behandelaar
- **WHEN** a reindex converts two zaken with the same behandelaar and the same group
- **THEN** that user and that group are read from Keycloak once

### Requirement: Documents are not read one by one
When a reindex lists informatieobjecten, the system SHALL convert the informatieobjecten that the list returns, instead
of reading each of them again. A combined reindex SHALL read the informatieobjecten of the zaken of one page together, in
calls of at most 100 informatieobjecten.

#### Scenario: Reindexing a page of documenten
- **WHEN** a `DOCUMENT` reindex processes a page of informatieobjecten
- **THEN** each informatieobject is converted from the list response, without a separate call to read it

#### Scenario: A combined reindex cannot read the informatieobjecten together
- **WHEN** the call that reads the informatieobjecten of a page of zaken fails
- **THEN** the system logs this and reads each of those informatieobjecten with a separate call

### Requirement: The zaken of a page of taken or documenten are read together
When `TAAK` or `DOCUMENT` is reindexed on its own, the system SHALL read the zaken of each page of taken or documenten,
with their eigenschappen, in one Zaken API call. The system SHALL refuse a zaak of which an eigenschap is not expanded.

#### Scenario: Two documenten of one zaakspecifiek geautoriseerde zaak
- **WHEN** a reindex processes a page with two documenten of a zaakspecifiek geautoriseerde zaak
- **THEN** that zaak and its eigenschappen are not read with separate calls, and both documenten are marked as
  zaakspecifiek geautoriseerd

#### Scenario: The zaken cannot be read together
- **WHEN** that call fails, or a zaak is not in its result
- **THEN** the system reads the zaak and its eigenschappen with separate calls, and the taken and documenten are indexed

### Requirement: Bounded concurrent pages of zaken
When a reindex covers `ZAAK`, the system SHALL process a small, fixed number of pages of zaken at the same time. A page
that fails SHALL NOT stop the other pages.

#### Scenario: One page fails
- **WHEN** one page of zaken cannot be read at all
- **THEN** the failure is logged and the zaken of the other pages are still indexed
