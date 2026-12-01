## Context

- **Delivery today.** `SessionRegistry` keeps a `SetMultimap<ScreenEvent, Session>`. A client sends `CREATE` /
  `DELETE` messages (`WebSocketSubscriptionMessageDecoder`, `SubscriptionType`) to add or remove a session for an
  event type and a resource id; `ANY` expands through `glob`. `ScreenEventObserver` (`@ObservesAsync`) sends each
  event to `listSessions(event)`. `create` checks nothing: any session can subscribe to any uuid, also to another
  user's `SIGNALERINGEN`. `WebSocketServerEndPoint.open` already reads the `LoggedInUser` from the `HttpSession`
  that `WebsocketHandshakeInterceptor` passes on, and refuses a connection without one. ZAC runs one replica
  (`charts/zac/values.yaml`, `replicaCount: 1`).
- **Events.** `ScreenEvent` has an opcode, a type, a `ScreenEventId` (resource and an optional detail; equality on
  the resource only) and an `actorUsername`. Events come from about 20 producers: REST services, `ZaakService`, the
  Flowable listeners and the `NotificationReceiver`, which creates events from Open Notificaties notifications
  with the functionele gebruiker as actor.
- **Frontend today.** `WebsocketService.addListener` sends `CREATE`, `removeListener` always sends `DELETE` (also
  when other callbacks on the same key remain), `suspendListener` drops events for 5 s after a write,
  `addListenerWithSnackbar` shows a toast unless `isCausedByCurrentUser`. Listeners live in zaak-view (6 and an
  invalidation effect when it opens), zaak-taken, zaak-documenten, taak-view, informatieobject-view, the toolbar,
  the dashboard cards, the Zaakafhandelparameters page and `BatchProcessService`.
- **Writes in the same tab.** `ZacQueryClient` applies `INVALIDATION_MAP` (ADR 0020) as the last `onSuccess` step:
  `refresh`, `markStale` or `none`, built from target helpers such as `zaak()`, `takenVanZaak()` and `planItems()`.
- **Rights.** In `zaak-rechten.rego`, `taak-rechten.rego` and `document-rechten.rego`, `lezen` depends on the
  user's rollen and zaaktypen and on three facts about the zaak: its zaaktype, whether it is zaakspecifiek
  geautoriseerd, and its geautoriseerde medewerkers. `PolicyService.readZaakRechtenForZaakZoekObject` already builds
  that `ZaakData` without calling Open Zaak.
- **Solr.** `autoSoftCommit` runs every 3 s, `autoCommit` every 15 s. ZAC indexes directly with `indexeerDirect`
  and has `IndexingService.softCommit()`. The werkvoorraad commits through
  `/rest/indexeren/commit-pending-changes-to-search-index` after a batch.
- **ADR 0008** (accepted): ZAC sends the screen event of a change it initiated when the external system confirms
  it, not when the notification arrives.

## Goals / Non-Goals

**Goals:**

- Every read in the cache follows every change it may see, whether a screen shows it or not.
- No user receives an event about a resource they may not read.
- A tab never reads again what it has just refreshed itself; the user's other tabs stay in sync without a toast
  about their own change.
- One place in the frontend decides what an event invalidates and whether it is announced.
- The design does not depend on the transport.

**Non-Goals:**

- Server-sent events. A follow-up replaces the WebSocket endpoint and the client source.
- More than one replica. The registry stays in memory, as today.
- A throttle for live lists or a rule for hidden tabs. Added later if the counters ask for it.
- Q-14 (a Form.io form against a `TAAK` refresh), which is a design question of its own.

## Decisions

### 1. A connection is a user and a tab, and the client sends nothing

`WebSocketServerEndPoint` registers a `Connection` with the session, the `HttpSession` and the tab id from the
handshake query parameter `clientId`. The user is read from the `HttpSession` at delivery time, the same
`LoggedInUser` REST calls use, so a change in rollen applies to events at the same moment it applies to reads. The
delivery code works on an interface `Connection { user, tabId, send(event) }`, so an SSE sink can implement it later.

*Alternative*: keep subscriptions and check rights in `create`. Rejected: reads that no screen subscribed to stay
stale, which is the cause of Q-31 and Q-37, and every screen keeps its own listener code.

### 2. The audience is determined once per event, with one OPA call

Per event ZAC builds an access descriptor and evaluates `lezen` for all connected users in one OPA call through a
new `screen-event-ontvangers.rego`, which imports the existing rules, so the policies stay the only source. An event
that concerns several zaken, or a werklijst right, sends one `vraag` per zaak or right in that one call, and the
users of any `vraag` receive it.

| Event types | Audience | Descriptor |
|---|---|---|
| `ZAAK`, `ZAAK_ROLLEN`, `ZAAK_TAKEN`, `ZAAK_BESLUITEN`, `ZAAK_INFORMATIEOBJECTEN`, `ZAAK_NOTITIES` | `lezen` on the zaak | the zaak |
| `TAAK` | `lezen` on the zaak of the taak | the zaak uuid variable of the task |
| `BESLUIT`, `BESLUIT_INFORMATIEOBJECTEN` | as its zaak | the zaak of the besluit |
| `ENKELVOUDIG_INFORMATIEOBJECT` | union over its zaken; without a zaak the users with the inbox werklijst right, which every user with the ontkoppelde documenten right has | its zaakinformatieobjecten |
| inbox and ontkoppelde documenten, productaanvragen | the matching right in `werklijst-rechten.rego` | none |
| `ZAAKTYPE_CONFIGURATIES`, mail templates, referentietabellen, BPMN process definitions | every connection | none; a zaaktype uuid in `detail` |
| `SIGNALERINGEN`, preferences, signalering settings | the connections of that user, or of the members of that group; group settings, which beheerders read, every connection | the username or group id, or the group with detail `group` |
| `ZAKEN_VERDELEN`, `ZAKEN_VRIJGEVEN`, `TAKEN_VERDELEN`, `TAKEN_VRIJGEVEN` | the connections of the user who started the batch | the actor |
| `ZOEKINDEX` | union of the audiences of the indexed objects | per object |

A producer may set the descriptor from the zaak it already holds. No producer does so yet, so ZAC reads the zaak
from Open Zaak and the zaaktype from the cached ZTC, as `readZaakRechten` does, memoized per zaak for 10 s and
cleared on `ZAAK` and `ZAAK_ROLLEN`, because both can change who may read the zaak. A batch of 300 zaken costs at
most 300 descriptor reads and 300 OPA calls, not 300 times the number of users.

An event about a resource that no longer exists, such as a deleted zaak or document, goes to nobody unless its zaak
is still memoized: its readers can no longer be determined, and ZAC sends no event it cannot check.

*Alternative*: the descriptor from Solr. Rejected: Solr is up to 3 s behind, and after a `ZAAK_ROLLEN` change an
event could reach a user who just lost access.

*Configuration to everyone*: configuration changes what every user sees (which zaaktypes they can start, the mail
templates in the mail form, dropdowns, process forms) and holds no personal data. The resource id stays the fixed
id of today, so old frontends keep matching.

### 3. Every event carries its origin

A request filter keeps `X-ZAC-Client-Id` in a request-scoped bean. `EventingService` stamps the tab id and the user
on every event created during that request. Background work that a request starts (`launchAsLoggedInUser`,
batches) carries the user but no tab id.

| Event comes from | The tab that made it | Other tabs, same user | Other users with access |
|---|---|---|---|
| the REST request itself | not sent | `byYou` | sent |
| background work started by that request | `byYou` | `byYou` | sent |
| a correlated notification echo | `byYou` | `byYou` | sent |
| another system or a cron job | sent | sent | sent |

The tab that made a synchronous change gets nothing, because `INVALIDATION_MAP` ran in `onSuccess`. Background work
finishes after that, so the tab needs the event. For a connection that several tabs share (a later SSE stream per
browser), the event carries `origin` to the actor's connections and the client drops an event with its own tab id.

### 4. Notification echoes are correlated on the resource URL

When ZAC writes to Open Zaak for a user, it records the resource URL and the action with the user and tab. The first
notification for exactly that URL and action takes that user as actor and removes the record. The match is on
identity, so the 15 s window only removes records whose notification never comes. A later notification behaves as
today: one extra refetch and a toast. ZAC logs the time between write and match, so the window can be tuned. The
echo is still delivered, so a real change by another system in the same window is not lost; it only loses its
toast.

### 5. Every write sends an event

New event types, names provisional: `MAIL_TEMPLATES`, `REFERENTIETABELLEN`, `BPMN_PROCESS_DEFINITIONS`,
`INBOX_PRODUCTAANVRAGEN`, `GEBRUIKERSVOORKEUREN`, `SIGNALERING_INSTELLINGEN`, plus events from the writes of
zaakafhandelparameters, the SmartDocuments mapping and the inbox and ontkoppelde documenten lists, which have none
today. A write that `INVALIDATION_MAP` marks `none` because nothing else reads it needs no event.

### 6. `ZOEKINDEX` after ZAC's own soft commit

The indexing service collects what it indexed for 500 ms, makes one `softCommit`, and then sends
`ZOEKINDEX.updated(ZAAK | TAAK | DOCUMENT)` to the union of the audiences. The event carries the object type, no ids.
The commit call of the werkvoorraad after a batch goes, and with it the endpoint, which nothing else calls. The `markStale` rules on the zoeken list in
`INVALIDATION_MAP` stay, so a list that opens before the event arrives still reads again.

### 7. One exhaustive map and one sync service in the frontend

`SCREEN_EVENT_MAP: { readonly [Type in ScreenEventType]: EventRule }` uses `Rule`, `applyRule` and the target helpers
of `invalidation.ts`, so a new event type without a rule does not compile. `ScreenEventSync` applies it to every
event and shows the toast: a rule may declare a notice, and the toast shows when the event is not `byYou`, a
refreshed read has an observer on screen, and the refetched data changed (structural sharing keeps an unchanged
result identical). One toast per entity per 2 s, so `ZAAK` + `ZAAK_ROLLEN` + `ZAAK_TAKEN` give one message.
`BatchProcessService` reads the event stream for batch progress; that is the only consumer outside the map.

### 8. No flag: routed delivery replaces the subscriptions in one layer

Routed delivery is the standard as soon as it lands. The same layer removes `SessionRegistry`, `SubscriptionType`
and its decoder, and the frontend stops sending subscription messages. Until the screen event map replaces them,
the screen listeners keep working as client-side filters on the events that arrive, because the client receives at
least every event it used to subscribe to. The endpoint ignores a message from a tab that still runs an older
frontend, so such a tab keeps its connection and receives what its user may read. The events stay compatible
because the payload only gains `byYou`.

*Alternative*: a flag that keeps the subscriptions until the new delivery is measured. Rejected: two delivery paths
to maintain and test, and a frontend that has to work with both.

### 9. One stack of five layers

Each layer is one pull request with `Solves PZ-13397` and leaves main working:

1. this OpenSpec change and the ADRs;
2. the user and tab of every connection and REST request;
3. the audience and the routed delivery, which removes the subscriptions;
4. the real actor of notification echoes, an event for every write, and `ZOEKINDEX`;
5. the frontend: `SCREEN_EVENT_MAP`, `ScreenEventSync`, no screen listeners, live lists, `WebsocketService` as a
   transport.

## Risks / Trade-offs

- **A wrong audience leaks or hides events** → the rule reuses `lezen`; rego tests mirror `zaak-rechten_test.rego`;
  itests cover a user without access and a zaakspecifiek geautoriseerde zaak.
- **OPA load: one call per event** → counters per event type and per descriptor source (producer or Open Zaak read)
  in the routed delivery layer, logged every 10 minutes; checked in TEST before a release.
- **Solr commit rate** → the 500 ms debounce bounds it to two soft commits per second; measured in TEST.
- **More events per user** → every reader gets every event it may read, but an event without an active query only
  marks reads stale; structural sharing makes an identical refetch invisible.
- **A tab that loses its connection misses events** → on reconnect `WebsocketService` invalidates the cached reads,
  as it does today. SSE with `Last-Event-ID` can replay later.
- **Itests that listen on the websocket now receive every event** → `WebSocketTestListener` filters on type and id.

## Migration Plan

1. Layer 2 adds the connection registry and the origin without changing delivery.
2. Layer 3 switches to routed delivery and removes the subscriptions. Screens keep working through their listeners,
   which filter the events on the client. Rollback is a revert of the layer.
3. Layer 4 adds the echo correlation, the missing events and `ZOEKINDEX`.
4. Layer 5 replaces every screen listener with the map in one step.

## Open Questions

- The final names of the new event types (provisional above).
- Whether phase 6 of the audit (PZ-13399, `x-invalidates`) is still needed; this change replaces most of it.
