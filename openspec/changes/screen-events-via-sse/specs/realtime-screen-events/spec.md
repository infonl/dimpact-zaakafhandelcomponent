## MODIFIED Requirements

### Requirement: A screen event that ZAC cannot route makes the clients read again

When ZAC cannot determine who may read an event because Open Zaak or OPA fails temporarily, ZAC SHALL try again with
backoff. When the last try fails, ZAC SHALL close every screen event stream that was open when the event arrived, so
that its client reconnects. ZAC SHALL NOT send the event to a stream whose user it did not check.

#### Scenario: Open Zaak is down while an echo arrives
- **GIVEN** a user who has a zaak open
- **WHEN** another user changes the zaak and Open Zaak is down until after the last try
- **THEN** the stream of the first user is closed
- **AND** the first user's screen reads the zaak again after it reconnects

#### Scenario: Open Zaak recovers during the retries
- **WHEN** Open Zaak recovers before the last try
- **THEN** ZAC sends the event to its readers and closes no stream

### Requirement: A client detects a dead connection and reads again after a reconnect

ZAC SHALL send the named event `heartbeat` on every screen event stream every 30 seconds, and SHALL set a random
reconnect delay of 1 to 6 seconds when the stream opens. ZAC SHALL close a stream that has not received the previous
heartbeat or that fails a send. The client SHALL let its `EventSource` reconnect a dropped stream, and SHALL replace a
stream that receives no event for 75 seconds. After every reconnect that follows a lost stream, the client SHALL mark
all cached reads stale and read the ones on screen again.

#### Scenario: A connection dies without a close frame
- **WHEN** the stream of a tab stops delivering events without closing
- **THEN** the tab reconnects within 75 seconds and reads the data on its screen again

#### Scenario: One client stops reading
- **WHEN** one client stops reading its stream
- **THEN** ZAC closes the stream of that client after its next heartbeat

### Requirement: A connection belongs to one user and one browser tab

ZAC SHALL stream screen events as server-sent events on `/rest/screen-events`, only to a session with a logged-in user
who has a read application role, and SHALL register the stream with that user and the tab id that the client passes as
the query parameter `tabId`. Without such a user ZAC SHALL answer 403 instead of a login redirect. ZAC SHALL determine
the user of a stream from its HTTP session each time it delivers an event, so that a change in the user's rollen
applies to events when it applies to REST calls. Signing out SHALL close the streams of that HTTP session and end the
HTTP session; a stream whose HTTP session ended otherwise SHALL close at its next heartbeat. After a refused stream the
client SHALL check the login with a REST call before it opens a new stream. It SHALL try a login check that fails
because ZAC does not answer again within 1 minute, and SHALL double the wait before the login check, up to 5 minutes,
only for a stream that is refused after a login check that succeeded.

#### Scenario: A connection without a logged-in user
- **WHEN** a client requests a screen event stream without a logged-in user in its session
- **THEN** ZAC answers 403 and delivers no event to it

#### Scenario: A connection of a user without a read role
- **WHEN** a logged-in user without a read application role requests a screen event stream
- **THEN** ZAC answers 403 and delivers no event to it

#### Scenario: A user loses a rol while connected
- **GIVEN** a user with an open stream who may read zaak A
- **WHEN** the user loses the rol that allows reading zaak A and zaak A changes afterwards
- **THEN** ZAC does not send the event about zaak A to that stream

#### Scenario: A user signs out
- **WHEN** a user with an open stream signs out of ZAC
- **THEN** ZAC closes the stream, its reconnect gets a 403, and the client checks the login before it opens a new one
- **AND** the other streams of that user in other HTTP sessions stay open

#### Scenario: The HTTP session of a stream expires
- **WHEN** the HTTP session of an open stream expires
- **THEN** ZAC closes the stream at its next heartbeat, and the reconnect gets a 403

#### Scenario: The server keeps refusing the stream of a logged-in user
- **WHEN** the login check succeeds but the next stream is refused again
- **THEN** the client waits twice as long before the next login check, and at most 5 minutes

#### Scenario: ZAC is down behind a proxy
- **GIVEN** a proxy that answers 5xx for the stream and the login check while ZAC is down
- **WHEN** ZAC answers again, after any length of time
- **THEN** the client opens a new stream within 1 minute

### Requirement: Only the two maps invalidate the cache

The frontend SHALL invalidate, refetch, reset or remove cached reads only by applying the map of writes or the map of
screen events, and SHALL read everything again after a lost screen event stream in the same service that applies the
map of screen events, because the events of that gap are lost. A search started again with the same parameters SHALL
show the cached result. A retry of a failed read that the user asks for SHALL read under a key of its own. A lint rule
SHALL reject every other invalidation, also in specs, and SHALL reject a comment that disables it.

#### Scenario: A component invalidates a read by hand
- **WHEN** a developer calls `invalidateQueries`, `refetch` or sets `refetchInterval` outside the files that apply the
  maps
- **THEN** `npm run lint` fails with a message that points to the two maps

#### Scenario: The websocket connection comes back
- **GIVEN** a stream that was lost for a while
- **WHEN** it opens again
- **THEN** every cached read is invalidated, so the reads on screen are read again

### Requirement: No read is repeated on every visit

Every read SHALL stay cached with the stale time of its neighbours, and the two maps SHALL keep it current. No query
SHALL set a stale time or a garbage collection time of 0. A request that changes something on the server, such as the
link that opens a document in the editor with a new WebDAV token, SHALL be a mutation with a rule in the map of
writes. The own writes on a taak and on the process of its zaak SHALL mark the taak stale without reading it, so that
an open taak form is not overwritten and the next visit reads the taak again. A refused screen event stream SHALL mark
the logged-in user stale, so that the login check before the next stream asks the server.

#### Scenario: The taak view opens after a write on the taak
- **GIVEN** a user who saved or assigned a taak
- **WHEN** the user opens that taak again
- **THEN** the taak view reads the taak again, while the open taak form was not read again after the write

#### Scenario: A developer reads without the cache
- **WHEN** a developer sets `staleTime: 0` or `gcTime: 0` on a query
- **THEN** `npm run lint` fails with a message that points to the two maps
