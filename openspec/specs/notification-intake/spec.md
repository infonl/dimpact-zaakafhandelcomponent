# notification-intake Specification

## Purpose

Defines how ZAC receives notifications from Open Notificaties or another producer: the endpoint contract of the
consumer OAS of the Notificaties API, NL GOV CloudEvents, error responses, recognising duplicates, and storing a
notification before ZAC acknowledges it.

## Requirements

### Requirement: The endpoint acknowledges a notification after storing it
`POST /rest/notificaties` SHALL store a valid, authenticated notification in the ZAC database and answer `204`
without waiting for its handling. ZAC SHALL answer `204` only after the notification is stored.

#### Scenario: A valid notification is stored and acknowledged
- **WHEN** Open Notificaties delivers a valid notification with the correct `Authorization` header
- **THEN** ZAC stores the notification and answers `204` with an empty body
- **AND** the handling of the notification happens after the response

#### Scenario: Storing fails
- **WHEN** the ZAC database is not available while a notification is delivered
- **THEN** ZAC answers `500` with an `application/problem+json` body, so that Open Notificaties delivers it again

### Requirement: Every response carries an API-version header
Every response of `POST /rest/notificaties` SHALL carry the header `API-version` with the version of the consumer
OAS that ZAC implements. This includes `204` and every error response.

#### Scenario: Success response
- **WHEN** ZAC answers `204` to a notification
- **THEN** the response has the header `API-version: 1.0.0`

#### Scenario: Error response
- **WHEN** ZAC answers `400`, `403`, `415` or `500`
- **THEN** the response has the header `API-version: 1.0.0`

### Requirement: Error responses are problem details
Every error response of `POST /rest/notificaties` SHALL have content type `application/problem+json` and a body of
the schema `Fout` of the consumer OAS. A `400` SHALL have a body of the schema `ValidatieFout` that names each invalid
field. An error body SHALL NOT contain a stack trace, an exception message or the content of the notification.

#### Scenario: Body is not JSON
- **WHEN** a client posts a body that cannot be read as JSON
- **THEN** ZAC answers `400` with a `ValidatieFout` whose `invalid-params` has one entry with name `nonFieldErrors`
- **AND** the notification is not stored

#### Scenario: Body is nested too deeply
- **WHEN** a client posts a JSON body that is nested more than 1000 levels deep
- **THEN** ZAC answers `400` with a `ValidatieFout` whose `invalid-params` has one entry with name `nonFieldErrors`
  and code `parse_error`, as for a body that is not JSON

#### Scenario: Required field is missing
- **WHEN** a client posts a notification without `resourceUrl`
- **THEN** ZAC answers `400` with a `ValidatieFout` with an `invalid-params` entry with name `resourceUrl` and code
  `required`

#### Scenario: Field has the wrong type
- **WHEN** a client posts a notification whose `aanmaakdatum` is not a date-time, or whose `hoofdObject` is not a URI
- **THEN** ZAC answers `400` with an `invalid-params` entry for that field with code `invalid`

#### Scenario: Field is too long
- **WHEN** a client posts a notification whose `kanaal` is longer than 50 characters, whose `resource` or `actie` is
  longer than 100 characters, whose `hoofdObject` or `resourceUrl` is longer than 1000 characters, or with a
  `kenmerken` value that is empty or longer than 1000 characters
- **THEN** ZAC answers `400` with an `invalid-params` entry for that field
- **AND** the notification is not stored

#### Scenario: Text that the database cannot store
- **WHEN** a client posts a notification with a NUL character (`\u0000`) or an unpaired UTF-16 surrogate (such as
  `\ud800`) in a string field, or in the name or the value of a kenmerk
- **THEN** ZAC answers `400` with an `invalid-params` entry with code `invalid` for that field, `kenmerken` for a
  kenmerk of a classic notification and `data` for the name of a CloudEvent `data` field
- **AND** the notification is not stored, so that it is not delivered again for a failure that cannot pass

#### Scenario: Kenmerk with a number or boolean value
- **WHEN** a producer sends a classic notification with a `kenmerken` value that is a JSON number or boolean
- **THEN** ZAC accepts it and uses the string form of that value as the kenmerk

#### Scenario: Wrong secret
- **WHEN** a client posts a notification with a missing or wrong `Authorization` header
- **THEN** ZAC answers `403` with a `Fout` body, does not read the body and stores nothing

#### Scenario: Unsupported content type
- **WHEN** a client posts with a content type that is neither `application/json` nor `application/cloudevents+json`
- **THEN** ZAC answers `415` with a `Fout` body

### Requirement: The notification model is generated from the consumer OAS
ZAC SHALL keep the consumer OAS of the Notificaties API in the repository. It SHALL generate the classic notification
model and the error models from it, so that a change to the OAS shows up as a build change.

#### Scenario: Build generates the model
- **WHEN** the build generates the API models
- **THEN** the classic notification model, `Fout` and `ValidatieFout` are generated from the vendored consumer OAS

### Requirement: aanmaakdatum is accepted in every ISO 8601 date-time format
ZAC SHALL accept `aanmaakdatum` (and a CloudEvent `time`) as any ISO 8601 date-time with an offset or `Z`, with 0 to 9
fraction digits, and with an extended or basic offset, in the years 1 to 9999.

#### Scenario: Seconds without fraction
- **WHEN** a notification has `aanmaakdatum` `2026-12-12T10:00:00Z`
- **THEN** ZAC accepts it

#### Scenario: Milliseconds and an offset
- **WHEN** a notification has `aanmaakdatum` `2026-12-12T11:00:00.123+01:00`
- **THEN** ZAC accepts it and handles it as `2026-12-12T10:00:00.123Z`

#### Scenario: Microseconds as sent by Open Zaak
- **WHEN** a notification has `aanmaakdatum` `2026-12-12T10:00:00.123456Z`
- **THEN** ZAC accepts it

#### Scenario: No offset
- **WHEN** a notification has `aanmaakdatum` `2026-12-12T10:00:00`, without an offset
- **THEN** ZAC answers `400` with an `invalid-params` entry for `aanmaakdatum`

#### Scenario: Year outside 1 to 9999
- **WHEN** a notification has `aanmaakdatum` `+999999999-12-12T10:00:00Z` or `-5000-12-12T10:00:00Z`, or a CloudEvent
  has such a `time`
- **THEN** ZAC answers `400` with an `invalid-params` entry for that field
- **AND** the notification is not stored

### Requirement: A notification with an unknown code is acknowledged and not handled
ZAC SHALL answer `204` to an authenticated, valid notification whose `kanaal`, `resource` or `actie` it does not know.
It SHALL log the unknown code and SHALL NOT store or handle the notification.

#### Scenario: Unknown kanaal
- **WHEN** a notification has kanaal `verzoeken`, which ZAC does not know
- **THEN** ZAC answers `204`, logs the unknown kanaal code and stores nothing

#### Scenario: Unknown actie
- **WHEN** a notification on kanaal `zaken` has actie `archive`, which ZAC does not know
- **THEN** ZAC answers `204`, logs the unknown actie code and stores nothing

#### Scenario: Test notification of an abonnement
- **WHEN** Open Notificaties sends the test notification of kanaal `test` to check the callback URL
- **THEN** ZAC answers `204`, logs it and stores nothing

### Requirement: A notification that ZAC handles names its resources by UUID
ZAC SHALL answer `400` to a notification that a handler of ZAC applies to, when the last segment of the path of its
resource URL or its main resource URL is not a UUID, because every handler finds its resource by that UUID and would
fail at every attempt. The ZGW APIs and the Objects API end the URL of every resource that ZAC handles in its UUID, also
of a resource nested under its zaak, such as a zaakeigenschap. The consumer OAS of the Notificaties API only demands a
URI; this rule is stricter on purpose. A notification that no handler applies to SHALL be accepted with any URI.

#### Scenario: Classic notification with a resourceUrl without a UUID
- **WHEN** a client posts a `zaken` notification of a zaak update whose `resourceUrl` is
  `https://openzaak.example.com/zaken/api/v1/zaken/not-a-uuid`, or a `file:` URL
- **THEN** ZAC answers `400` with an `invalid-params` entry for `resourceUrl` with code `invalid`
- **AND** the notification is not stored

#### Scenario: CloudEvent whose resource URL has no UUID
- **WHEN** a CloudEvent of a handled type has a resource URL without a UUID as last segment
- **THEN** ZAC answers `400` with an `invalid-params` entry for the attribute that gave that URL: `dataref`,
  `data.resourceUrl`, `subject` or `data.hoofdObject`

#### Scenario: Notification that no handler applies to
- **WHEN** a client posts a notification that no handler of ZAC applies to, whose URLs do not end in a UUID
- **THEN** ZAC answers `204`

### Requirement: The endpoint accepts NL GOV CloudEvents
ZAC SHALL accept a CloudEvent of specversion `1.0` on `POST /rest/notificaties`, in structured mode
(`application/cloudevents+json`) and in binary mode (`ce-*` headers with a JSON body). It SHALL read type
`nl.overheid.<kanaal>.<resource>.<actie>` into the same change event as the classic notification.

#### Scenario: Structured CloudEvent from Open Notificaties
- **WHEN** Open Notificaties delivers a CloudEvent with type `nl.overheid.zaken.status.create`, subject the UUID of
  the status, and data with `hoofdObject` set to the zaak URL
- **THEN** ZAC stores a change event for kanaal `zaken`, resource `status`, actie `create`, with that zaak as main
  resource and the URL of that status in the Zaken API as resource URL
- **AND** ZAC answers `204`

#### Scenario: Binary CloudEvent
- **WHEN** a producer posts a JSON body with headers `ce-specversion: 1.0`, `ce-id`, `ce-source`,
  `ce-type: nl.overheid.documenten.enkelvoudiginformatieobject.create` and `ce-subject`
- **THEN** ZAC stores the same change event as for the same event in structured mode

#### Scenario: CloudEvent with a dataref
- **WHEN** a CloudEvent carries a `dataref` attribute
- **THEN** ZAC uses the `dataref` as the resource URL instead of deriving it from the subject

#### Scenario: CloudEvent without a required attribute
- **WHEN** a CloudEvent has no `id`, `source`, `specversion` or `type`
- **THEN** ZAC answers `400` with an `invalid-params` entry for each missing attribute

#### Scenario: CloudEvent attribute is too long
- **WHEN** a CloudEvent has an `id` or `source` that is longer than 1000 bytes in UTF-8, or a `dataref`,
  `data.hoofdObject` or `data.resourceUrl`, or a resource URL derived from its `subject`, that is longer than 1000
  characters
- **THEN** ZAC answers `400` with an `invalid-params` entry for that attribute, `subject` for a derived resource URL
- **AND** the CloudEvent is not stored

#### Scenario: CloudEvent id and source of multibyte characters
- **WHEN** a CloudEvent has an `id` and a `source` of 1000 characters each, which take 4 bytes each in UTF-8
- **THEN** ZAC answers `400` with an `invalid-params` entry for `id` and for `source`, because together they would not
  fit in the database index that recognises a second delivery

#### Scenario: CloudEvent kenmerk value is empty or too long
- **WHEN** a CloudEvent has a `data` field that ZAC keeps as a kenmerk, with a value that is empty or longer than 1000
  characters
- **THEN** ZAC answers `400` with an `invalid-params` entry for that field, as for a classic notification
- **AND** the CloudEvent is not stored

#### Scenario: CloudEvent subject that cannot be part of a URL
- **WHEN** ZAC derives the resource URL of a CloudEvent from its `subject`, and the `subject` cannot be a segment of a
  URI path, for example `a b`
- **THEN** ZAC answers `400` with an `invalid-params` entry for `subject`
- **AND** the CloudEvent is not stored

#### Scenario: CloudEvent kenmerk with a number or boolean value
- **WHEN** a CloudEvent has a `data` field with a JSON number or boolean value
- **THEN** ZAC keeps that field as a kenmerk with the string form of the value, as for a classic notification

#### Scenario: CloudEvent without a time
- **WHEN** a CloudEvent has no `time`, which CloudEvents 1.0 makes optional
- **THEN** ZAC accepts it and uses the moment it received the CloudEvent as the creation time
- **AND** ZAC does not pair it with a classic notification as its twin

#### Scenario: CloudEvent whose resource URL cannot be derived
- **WHEN** a CloudEvent has no `dataref` and no `data.resourceUrl`, and ZAC cannot derive the resource URL from its
  `subject`, for example because no Objects API is configured for an `objecten` event
- **THEN** ZAC answers `204`, logs a warning and stores nothing, as for a classic notification that ZAC cannot handle

#### Scenario: CloudEvent type that ZAC does not know
- **WHEN** a CloudEvent has a type that does not start with `nl.overheid.` or names a kanaal, resource or actie
  that ZAC does not know
- **THEN** ZAC answers `204`, logs the unknown type and stores nothing

### Requirement: A delivery of a notification that ZAC already received is not handled again
ZAC SHALL identify a CloudEvent by `source` plus `id`, and a classic notification by its `kanaal`, `hoofdObject`,
`resource`, `resourceUrl`, `actie` and `aanmaakdatum`. A delivery whose identity ZAC already stored within the last
2 days SHALL be answered with `204` without being handled again, unless that notification failed for good.

#### Scenario: Open Notificaties delivers a notification again
- **WHEN** Open Notificaties delivers a notification that ZAC stored 20 hours earlier, whatever its state
- **THEN** ZAC answers `204` and does not store or handle it again

#### Scenario: Two ZAC instances receive the same notification at the same time
- **WHEN** two ZAC instances receive the same notification at the same moment
- **THEN** both answer `204` and ZAC stores and handles the notification once

#### Scenario: A delivery after the retention period
- **WHEN** a notification arrives again 3 days after ZAC received it
- **THEN** ZAC stores and handles it as a new notification

#### Scenario: A delivery of a notification that failed for good
- **WHEN** Open Notificaties delivers a notification again that failed for good
- **THEN** ZAC answers `204` and schedules the handlers that failed again, with a fresh number of attempts

### Requirement: A classic notification and its CloudEvent twin are handled once
ZAC SHALL treat a classic notification and a CloudEvent as twins when kanaal, resource, actie, resource UUID and main
resource UUID are equal and their creation times are equal when cut to the whole second. It SHALL handle only the
first of two twins, and pair each delivery with at most one twin, so that different changes are never merged.

#### Scenario: Classic notification first, CloudEvent later
- **WHEN** ZAC receives a classic notification of a zaak update with `aanmaakdatum` `2026-12-12T10:00:00.123456Z`,
  and then a CloudEvent of the same zaak update with `time` `2026-12-12T10:00:00Z`
- **THEN** ZAC answers `204` to both, handles the classic notification and does not handle the CloudEvent

#### Scenario: CloudEvent first, classic notification later
- **WHEN** ZAC receives the CloudEvent first and the classic notification of the same change after it
- **THEN** ZAC handles the CloudEvent and does not handle the classic notification

#### Scenario: Two changes in the same second
- **WHEN** a zaak is updated twice within one second, and ZAC receives both changes as classic notifications and as
  CloudEvents
- **THEN** ZAC handles two of the four deliveries, one for each change, and recognises the other two as their twins

#### Scenario: Twin of a notification that failed for good
- **WHEN** ZAC receives the CloudEvent twin of a classic notification that failed for good, or the other way round
- **THEN** ZAC answers `204` and schedules the handlers that failed again, with a fresh number of attempts, as for a
  delivery of the notification that failed for good

#### Scenario: Redelivery of a twin
- **WHEN** Open Notificaties delivers again a CloudEvent that ZAC recognised as a twin
- **THEN** ZAC answers `204` and handles nothing

#### Scenario: Redelivery of a twin whose original failed for good
- **WHEN** Open Notificaties delivers again a CloudEvent that ZAC recognised as a twin, and the notification it is the
  twin of failed for good
- **THEN** ZAC answers `204` and schedules the handlers of that notification that failed again, as for a delivery of
  the notification that failed for good

#### Scenario: Same kind of change of another resource
- **WHEN** a classic notification and a CloudEvent have the same kanaal, resource, actie and second, but name
  different resources
- **THEN** ZAC handles both
