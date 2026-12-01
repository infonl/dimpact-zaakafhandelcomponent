## ADDED Requirements

### Requirement: A screen event that ZAC cannot route makes the clients read again

When ZAC cannot determine who may read an event because Open Zaak or OPA fails temporarily, ZAC SHALL try again with
backoff. When the last try fails, ZAC SHALL close every screen event connection that was open when the event arrived,
with the close code `4000`. ZAC SHALL NOT send the event to a connection whose user it did not check.

#### Scenario: Open Zaak is down while an echo arrives
- **GIVEN** a user who has a zaak open
- **WHEN** another user changes the zaak and Open Zaak is down until after the last try
- **THEN** the connection of the first user is closed with code `4000`
- **AND** the first user's screen reads the zaak again after it reconnects

#### Scenario: Open Zaak recovers during the retries
- **WHEN** Open Zaak recovers before the last try
- **THEN** ZAC sends the event to its readers and closes no connection

### Requirement: A client detects a dead connection and reads again after a reconnect

ZAC SHALL send a heartbeat frame on every connection every 30 seconds, without waiting for a slow client. ZAC SHALL
close a connection that has not read the previous heartbeat or that fails a send. The client SHALL reconnect when it
receives no frame for 75 seconds, and SHALL check this when the tab becomes visible or the browser comes online.
After every reconnect that follows a lost connection, the client SHALL mark all cached reads stale and read the ones
on screen again.

#### Scenario: A connection dies without a close frame
- **WHEN** the connection of a tab stops delivering frames without closing
- **THEN** the tab reconnects within 75 seconds and reads the data on its screen again

#### Scenario: One client stops reading
- **WHEN** one client stops reading its connection
- **THEN** the heartbeats of the other connections are not delayed, and ZAC closes the connection of that client

### Requirement: The readers of a zaak are exact also when they change

A write that changes who may read a zaak, such as a change of its zaakspecifiek geautoriseerde medewerkers, its
behandelaar or its marking, SHALL clear the remembered facts of that zaak before its next event is routed. A write
that can take readers away SHALL note who could read the zaak before it starts, whenever a user is connected, so that
the event of the change reaches them even if ZAC had not seen the zaak before. A `ZAAK`
or `ZAAK_ROLLEN` event SHALL go to the users who could read the zaak before the change and to those who can read it
after the change. A `DELETED` event of a zaak that Open Zaak no longer returns SHALL go to the readers of the last
facts that ZAC remembered.

#### Scenario: A zaakspecifiek geautoriseerde medewerker is removed
- **WHEN** a beheerder removes medewerker M from the zaakspecifiek geautoriseerde medewerkers of zaak A
- **THEN** M receives the event of that change and no later event about zaak A

#### Scenario: A medewerker is removed from a zaak that ZAC has not seen since a restart
- **GIVEN** ZAC restarted and has seen no event of zaak A since
- **WHEN** a beheerder removes medewerker M from the zaakspecifiek geautoriseerde medewerkers of zaak A
- **THEN** M receives the event of that change and no later event about zaak A

#### Scenario: A zaak is deleted
- **GIVEN** users who had zaak A on screen
- **WHEN** zaak A is deleted in Open Zaak
- **THEN** those users receive the `DELETED` event of zaak A

### Requirement: Every way a taak ends sends a screen event

When a taak ends, by completion, by ending its zaak, by deletion or by the end of its process, ZAC SHALL send `TAAK`
for the taak and `ZAAK_TAKEN` for its zaak after the Flowable transaction commits.

#### Scenario: A zaak is ended with an open taak
- **GIVEN** a user who has the taken of zaak A on screen
- **WHEN** another user ends zaak A while one of its taken is open
- **THEN** the taak shows as ended on the first user's screen

### Requirement: ZAC recovers from an OPA restart and a Solr outage

ZAC SHALL deploy its policies to OPA again when OPA reports a missing rule and when its periodic check finds the
policies missing, and SHALL report itself as not ready while its last check found the policies missing or OPA
unreachable. The readiness check SHALL NOT call OPA itself. A change that ZAC could not
index while Solr was down SHALL be indexed when Solr is back, followed by a `ZOEKINDEX` event.

#### Scenario: The OPA sidecar restarts
- **WHEN** the OPA sidecar restarts without policies
- **THEN** ZAC deploys the policies again within 30 seconds, without a restart of ZAC

#### Scenario: Solr is down during a change
- **WHEN** a zaak changes while Solr is down
- **THEN** the zaak is indexed after Solr is back, and the lists show the change

## MODIFIED Requirements

### Requirement: A notification echo of ZAC's own write keeps the user who made it

When ZAC writes a resource to Open Zaak on behalf of a user, it SHALL record the resource URL, the action, the time
and the browser tab. A notification SHALL match a record only when its resource and action are the same and its
`aanmaakdatum` is at most 5 seconds from the recorded time. The recorded time SHALL be the `Date` header of the
response of the ZGW API, so that a clock difference between ZAC and Open Zaak does not matter, and ZAC's own clock
only when that header is missing. The matching notification SHALL produce events with that
user as actor and SHALL use up the record. The tab that made the write SHALL NOT receive the echo. When ZAC already
sent the screen events of the write directly, the echo SHALL NOT send them again, but SHALL keep its other effects.

#### Scenario: The echo arrives in time
- **WHEN** user A adds a betrokkene to a zaak and the `rol` notification arrives 3 seconds later
- **THEN** the `ZAAK_ROLLEN` event is marked as `byYou` for the other connections of user A and gives user A no toast

#### Scenario: The echo arrives late
- **WHEN** user A adds a betrokkene to a zaak and Open Notificaties delivers the `rol` notification 4 minutes later
- **THEN** the event is marked as `byYou` for the other connections of user A and gives user A no toast

#### Scenario: The clocks of ZAC and Open Zaak differ
- **GIVEN** the clock of Open Zaak runs 30 seconds ahead of the clock of ZAC
- **WHEN** user A changes a zaak in ZAC and its notification arrives
- **THEN** the notification matches the write of user A

#### Scenario: A notification for an older write
- **WHEN** a notification arrives whose `aanmaakdatum` is 20 seconds before the recorded write
- **THEN** it does not use up the record and is treated as a change by the functionele gebruiker

#### Scenario: A second notification for the same resource
- **WHEN** a second notification for the same resource and action arrives after the first was matched
- **THEN** it is treated as a change by the functionele gebruiker

#### Scenario: A zaak changed in ZAC
- **WHEN** user A changes the omschrijving of a zaak in ZAC
- **THEN** other users who may read the zaak receive the `ZAAK` event after commit, without waiting for Open
  Notificaties
- **AND** the notification of that change sends no second `ZAAK` event

### Requirement: The change toast is shown centrally and only for changes by others

The frontend SHALL show a change toast only when the rule of the event declares a notice, the event is not marked as
`byYou`, a read it refreshed is shown on screen, and the data read again differs from the cached data. The toast of a
document added to a zaak is the exception: it SHALL be shown when the documents of the zaak are on screen, also for
an event marked as `byYou` and also when an earlier event already read the list again, once per
zaakinformatieobject. It SHALL show at most one toast per entity per 2 seconds.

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

#### Scenario: The document list was already read again
- **GIVEN** a user who has the documents of a zaak on screen
- **WHEN** a document event reads the list again before the event of the added document arrives
- **THEN** the user still sees the toast of the added document, once

#### Scenario: Another user changes a listed document
- **GIVEN** a user who has the documents of a zaak on screen
- **WHEN** another user changes or locks one of those documents
- **THEN** the list shows the change and no toast is shown

### Requirement: A connection belongs to one user and one browser tab

ZAC SHALL accept a websocket connection only from a session with a logged-in user who has a read application role,
and SHALL register it with that user and the tab id that the client passes in the handshake. ZAC SHALL determine the
user of a connection from its HTTP session each time it delivers an event, so that a change in the user's rollen
applies to events when it applies to REST calls. Signing out SHALL close the connections of that HTTP session with code 1008 and end the HTTP session.

#### Scenario: A connection without a logged-in user
- **WHEN** a client opens a websocket connection without a logged-in user in its session
- **THEN** ZAC closes the connection and delivers no event to it

#### Scenario: A connection of a user without a read role
- **WHEN** a logged-in user without a read application role opens a websocket connection
- **THEN** ZAC closes the connection with code 1008 and delivers no event to it

#### Scenario: A user loses a rol while connected
- **GIVEN** a user with an open connection who may read zaak A
- **WHEN** the user loses the rol that allows reading zaak A and zaak A changes afterwards
- **THEN** ZAC does not send the event about zaak A to that connection

#### Scenario: A user signs out
- **WHEN** a user with an open connection signs out of ZAC
- **THEN** ZAC closes the connection with code 1008
- **AND** the other connections of that user in other HTTP sessions stay open
