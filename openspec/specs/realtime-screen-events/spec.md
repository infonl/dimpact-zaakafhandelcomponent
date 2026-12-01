# realtime-screen-events Specification

## Purpose
Defines how ZAC delivers screen events to the browser tabs that may read them, without subscriptions: who receives
an event, how a user's own change and the echo of ZAC's own writes are marked, when lists hear that the search index
changed, and how the frontend turns every event into cache invalidation and a single change toast.

## Requirements

### Requirement: A connection belongs to one user and one browser tab

ZAC SHALL accept a websocket connection only from a session with a logged-in user, and SHALL register it with that
user and the tab id that the client passes in the handshake. ZAC SHALL determine the user of a connection from its
HTTP session each time it delivers an event, so that a change in the user's rollen applies to events when it applies
to REST calls.

#### Scenario: A connection without a logged-in user
- **WHEN** a client opens a websocket connection without a logged-in user in its session
- **THEN** ZAC closes the connection and delivers no event to it

#### Scenario: A user loses a rol while connected
- **GIVEN** a user with an open connection who may read zaak A
- **WHEN** the user loses the rol that allows reading zaak A and zaak A changes afterwards
- **THEN** ZAC does not send the event about zaak A to that connection

### Requirement: ZAC sends every screen event to the connections that may read the resource

ZAC SHALL send each screen event to every connection whose user may read the resource of
the event, whether or not the client subscribed to it, and to no other connection. A user may read a zaak, taak or
besluit event when the policy `lezen` allows the user to read the zaak, and a document event when they may read one
of the zaken of the document. ZAC SHALL decide who may read one event with at most one OPA call for all connected
users, also when the event concerns several zaken.

#### Scenario: A document in two zaken changes
- **WHEN** a document that belongs to zaak Y and zaak Z changes
- **THEN** ZAC sends the event to the users who may read zaak Y or zaak Z
- **AND** ZAC asks OPA once for that event

#### Scenario: A document without a zaak changes
- **WHEN** a document in the inbox changes
- **THEN** ZAC sends the event to the users with the werklijst right for inbox documenten

#### Scenario: A zaak changes
- **GIVEN** user A who may read zaak Z, and user B whose zaaktypen do not include the zaaktype of zaak Z, both
  connected
- **WHEN** zaak Z changes
- **THEN** ZAC sends the `ZAAK` event of zaak Z to the connection of user A
- **AND** not to the connection of user B

#### Scenario: A zaakspecifiek geautoriseerde zaak changes
- **GIVEN** a zaakspecifiek geautoriseerde zaak Z with user A as geautoriseerde medewerker, and user B who may read
  the zaaktype but is not a geautoriseerde medewerker and has no rol that overrides the marking
- **WHEN** zaak Z changes
- **THEN** ZAC sends the event to user A and not to user B

#### Scenario: A taak changes
- **WHEN** a taak of zaak Z changes
- **THEN** ZAC sends the `TAAK` event to the connections of the users who may read zaak Z

#### Scenario: An older frontend asks to subscribe
- **WHEN** a tab that runs an older frontend sends a `CREATE` or `DELETE` subscription message
- **THEN** ZAC ignores the message, keeps the connection open and keeps delivering by audience

### Requirement: Configuration events go to every connection

ZAC SHALL send events about configuration (zaakafhandelparameters, the SmartDocuments mapping, mail templates and
their koppelingen, referentietabellen, BPMN process definitions) to every connection. When the configuration belongs
to one zaaktype, the event SHALL carry the zaaktype uuid as detail and keep the fixed resource id.

#### Scenario: A mail template changes
- **WHEN** a beheerder changes a mail template
- **THEN** every connection receives the mail templates event

#### Scenario: The configuration of one zaaktype changes
- **WHEN** a beheerder saves the zaakafhandelparameters of zaaktype T
- **THEN** every connection receives the `ZAAKTYPE_CONFIGURATIES` event with its fixed resource id and the uuid of
  zaaktype T as detail

### Requirement: Personal and batch events go only to their user

ZAC SHALL send events about signaleringen, preferences and signalering settings only to the connections of the user
they belong to, or, for a signalering for a group, to the connections of the members of that group. ZAC SHALL send
batch progress events only to the connections of the user who started the batch.

#### Scenario: Another user's signaleringen change
- **GIVEN** users A and B, both connected
- **WHEN** a signalering for user A is created
- **THEN** only the connections of user A receive the `SIGNALERINGEN` event

#### Scenario: A signalering for a group is created
- **GIVEN** user A who is a member of group G, and user B who is not, both connected
- **WHEN** a signalering for group G is created
- **THEN** only the connections of user A receive the `SIGNALERINGEN` event

#### Scenario: A batch reports its progress
- **WHEN** user A distributes a selection of zaken
- **THEN** the `ZAKEN_VERDELEN` events of that batch go only to the connections of user A

### Requirement: The tab that made a change does not receive its own event

Every REST call of the frontend SHALL send its tab id in the `X-ZAC-Client-Id` header. ZAC SHALL mark every screen
event created during a REST request with that tab id and the logged-in user, and SHALL NOT send such an event to the
connection of that tab. ZAC SHALL send it to the other connections of the same user marked as `byYou`. An event
from background work that a request started SHALL carry the user and SHALL reach every connection of that user,
marked as `byYou`.

#### Scenario: A user changes a zaak in one of two tabs
- **GIVEN** user A with the same zaak open in tab 1 and tab 2
- **WHEN** user A changes the zaak in tab 1
- **THEN** tab 1 receives no event for that change
- **AND** tab 2 receives the event marked as `byYou`, reads the zaak again and shows no toast

#### Scenario: A batch started by the user finishes
- **WHEN** user A starts distributing zaken in tab 1
- **THEN** tab 1 receives the events of the batch marked as `byYou`

#### Scenario: Another user sees the change
- **GIVEN** user B with the zaak open
- **WHEN** user A changes the zaak
- **THEN** user B receives the event, not marked as `byYou`

### Requirement: A notification echo of ZAC's own write keeps the user who made it

When ZAC writes a resource to Open Zaak on behalf of a user, it SHALL record the resource URL and the action. The
first notification for exactly that resource and action within 15 seconds SHALL produce events with that user as
actor and SHALL use up the record. ZAC SHALL still deliver the echo to all connections of the audience.

#### Scenario: The echo arrives in time
- **WHEN** user A adds a betrokkene to a zaak and the `rol` notification arrives 3 seconds later
- **THEN** the `ZAAK_ROLLEN` event is marked as `byYou` for the connections of user A and gives user A no toast

#### Scenario: The echo arrives late
- **WHEN** the notification arrives after 15 seconds
- **THEN** ZAC treats it as a change by the functionele gebruiker, as before this capability existed

#### Scenario: A second notification for the same resource
- **WHEN** a second notification for the same resource and action arrives after the first was matched
- **THEN** it is treated as a change by the functionele gebruiker

### Requirement: Every write that others may read sends a screen event

ZAC SHALL send a screen event after every write whose result another user or another tab may read, including writes
of mail templates and their koppelingen, referentietabellen, BPMN process definitions, zaakafhandelparameters and
the SmartDocuments mapping, inbox and ontkoppelde documenten, preferences and signalering settings. ZAC SHALL send it
after the change is committed or confirmed by the external system.

#### Scenario: A referentietabel changes
- **WHEN** a beheerder adds a value to a referentietabel
- **THEN** every connection receives the referentietabellen event after the change is committed

#### Scenario: A rolled-back write
- **WHEN** the transaction of a write rolls back
- **THEN** ZAC sends no event for it

#### Scenario: A user chooses or clears the active search of a werklijst
- **GIVEN** a user with the same werklijst open in two tabs
- **WHEN** the user chooses a saved search in one tab, or changes a filter so that the active search is cleared
- **THEN** ZAC sends no event, because the active search is the working state of one screen, and the other tab keeps
  its own search

### Requirement: Lists refresh when the search index shows the change

After indexing, ZAC SHALL commit the search index itself, at most once per 500 milliseconds, and SHALL then send a
`ZOEKINDEX` event with only the object type (`ZAAK`, `TAAK` or `DOCUMENT`) to the union of the audiences of the
indexed objects. When the commit fails, ZAC SHALL send no `ZOEKINDEX` event. The frontend SHALL read the open
searches, werklijsten and dashboard cards of that object type again when it receives the event.

#### Scenario: A zaak gets a new behandelaar
- **GIVEN** a user with a zaken werkvoorraad open that shows zaak Z
- **WHEN** zaak Z gets a new behandelaar
- **THEN** the werkvoorraad shows the new behandelaar without a reload and without a timer

#### Scenario: Many zaken are indexed at once
- **WHEN** ZAC indexes 300 zaken within one second
- **THEN** ZAC commits the search index at most twice in that second and sends at most two `ZOEKINDEX` events of
  type `ZAAK`

#### Scenario: The commit of the search index fails
- **WHEN** ZAC cannot commit the search index
- **THEN** ZAC sends no `ZOEKINDEX` event for that commit

### Requirement: The search index event goes to everyone when its readers are unknown

ZAC SHALL send a `ZOEKINDEX` event to every connection when the commit contains a removed object, which has no facts
left to decide who may read it, or objects of more than 50 different readerships, which would make one OPA request
too large. A readership is the object kind with its zaaktype and zaakspecifieke autorisatie.

#### Scenario: A taak is removed from the search index
- **WHEN** ZAC removes a taak from the search index
- **THEN** every connection receives a `ZOEKINDEX` event of type `TAAK` without an identifier

#### Scenario: Zaken of many zaaktypen are indexed at once
- **WHEN** one commit contains zaken of more than 50 different readerships
- **THEN** every connection receives one `ZOEKINDEX` event of type `ZAAK` without an identifier

### Requirement: One exhaustive map turns every event into cache invalidation

The frontend SHALL have a map with a rule for every screen event type, checked at compile time, that names the reads
an event invalidates and whether they are read again or only marked stale, with the same rules and target helpers as
the map of writes. One service SHALL apply it to every event received. No screen SHALL subscribe to screen events
for data; batch progress is the only consumer outside the map.

#### Scenario: A new event type without a rule
- **WHEN** a developer adds a screen event type without adding its rule
- **THEN** the frontend does not compile

#### Scenario: An event for a read that is not on screen
- **GIVEN** a cached mail template list that no open screen shows
- **WHEN** a mail templates event arrives
- **THEN** the list is marked stale, so the mail form reads it again when it opens

#### Scenario: A zaak opened by its identificatie
- **GIVEN** a zaak that a route or a document view read by its identificatie
- **WHEN** an event about that zaak arrives, or the user changes the zaak in the same tab
- **THEN** that read is marked stale, so the next visit reads the zaak again

#### Scenario: The document view shows an older version
- **GIVEN** a user who opened an older version of a document
- **WHEN** another user changes the document
- **THEN** the document view reads the newest version again and keeps showing the older version the user opened

### Requirement: Only the two maps invalidate the cache

The frontend SHALL invalidate, refetch, reset or remove cached reads only by applying the map of writes or the map of
screen events, and SHALL read everything again after a lost websocket connection in the same service that applies the
map of screen events, because the events of that gap are lost. A search started again with the same parameters SHALL
show the cached result. A retry of a failed read that the user asks for SHALL read under a key of its own. A lint rule
SHALL reject every other invalidation, also in specs, and SHALL reject a comment that disables it.

#### Scenario: A component invalidates a read by hand
- **WHEN** a developer calls `invalidateQueries`, `refetch` or sets `refetchInterval` outside the files that apply the
  maps
- **THEN** `npm run lint` fails with a message that points to the two maps

#### Scenario: The websocket connection comes back
- **GIVEN** a connection that was lost for a while
- **WHEN** it opens again
- **THEN** every cached read is invalidated, so the reads on screen are read again

### Requirement: No read is repeated on every visit

Every read SHALL stay cached with the stale time of its neighbours, and the two maps SHALL keep it current. No query
SHALL set a stale time or a garbage collection time of 0. A request that changes something on the server, such as the
link that opens a document in the editor with a new WebDAV token, SHALL be a mutation with a rule in the map of
writes. The own writes on a taak and on the process of its zaak SHALL mark the taak stale without reading it, so that
an open taak form is not overwritten and the next visit reads the taak again. A lost websocket connection SHALL mark
the logged-in user stale, so that the login check before the next connection asks the server.

#### Scenario: The taak view opens after a write on the taak
- **GIVEN** a user who saved or assigned a taak
- **WHEN** the user opens that taak again
- **THEN** the taak view reads the taak again, while the open taak form was not read again after the write

#### Scenario: A developer reads without the cache
- **WHEN** a developer sets `staleTime: 0` or `gcTime: 0` on a query
- **THEN** `npm run lint` fails with a message that points to the two maps

### Requirement: The change toast is shown centrally and only for changes by others

The frontend SHALL show a change toast only when the rule of the event declares a notice, the event is not marked as
`byYou`, a read it refreshed is shown on screen, and the data read again differs from the cached data. The toast of a
document added to a zaak is the exception: it SHALL also be shown for an event marked as `byYou`, for its link to the
document. It SHALL show at most one toast per entity per 2 seconds.

#### Scenario: Another user changes the open zaak
- **WHEN** another user changes the zaak shown on screen
- **THEN** the screen updates and shows one toast, also when `ZAAK`, `ZAAK_ROLLEN` and `ZAAK_TAKEN` arrive together

#### Scenario: The user's own change in another tab
- **WHEN** an event marked as `byYou` arrives
- **THEN** the screen updates and shows no toast

#### Scenario: A change to a zaak that is not on screen
- **WHEN** an event arrives for a zaak that no open screen shows
- **THEN** no toast is shown

#### Scenario: A document is added to the zaak for the user
- **GIVEN** a user who has the documents of a zaak on screen
- **WHEN** a document is added to the zaak, also when SmartDocuments adds it for this user and the event is `byYou`
- **THEN** the user sees the toast that names the document, with the *bekijken* action that opens it

#### Scenario: Another user changes a listed document
- **GIVEN** a user who has the documents of a zaak on screen
- **WHEN** another user changes or locks one of those documents
- **THEN** the list shows the change and no toast is shown
