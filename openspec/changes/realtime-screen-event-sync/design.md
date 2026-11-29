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
new `screen-event-ontvangers.rego`, which imports the existing rules, so the policies stay the only source.

| Event types | Audience | Descriptor |
|---|---|---|
| `ZAAK`, `ZAAK_ROLLEN`, `ZAAK_TAKEN`, `ZAAK_BESLUITEN`, `ZAAK_INFORMATIEOBJECTEN`, `ZAAK_NOTITIES` | `lezen` on the zaak | the zaak |
| `TAAK` | `lezen` on the zaak of the taak | the zaak uuid variable of the task |
| `BESLUIT`, `BESLUIT_INFORMATIEOBJECTEN` | as its zaak | the zaak of the besluit |
| `ENKELVOUDIG_INFORMATIEOBJECT` | union over its zaken; without a zaak the users with the inbox or ontkoppelde documenten werklijst right | its zaakinformatieobjecten |
| inbox and ontkoppelde documenten, productaanvragen | the matching right in `werklijst-rechten.rego` | none |
| `ZAAKTYPE_CONFIGURATIES`, mail templates, referentietabellen, BPMN process definitions | every connection | none; a zaaktype uuid in `detail` |
| `SIGNALERINGEN`, preferences, signalering settings | the connections of that user | the username |
| `ZAKEN_VERDELEN`, `ZAKEN_VRIJGEVEN`, `TAKEN_VERDELEN`, `TAKEN_VRIJGEVEN` | the connections of the user who started the batch | the actor |
| `ZOEKINDEX` | union of the audiences of the indexed objects | per object |

The descriptor comes from the zaak the producer already holds; otherwise ZAC reads the zaak from Open Zaak and the
zaaktype from the cached ZTC, as `readZaakRechten` does, memoized per zaak for 10 s and cleared on `ZAAK_ROLLEN`.
A batch of 300 zaken costs at most 300 descriptor reads and 300 OPA calls, not 300 times the number of users.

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
The commit call of the werkvoorraad after a batch goes, and so does the `markStale` rule on the zoeken list.

### 7. One exhaustive map and one sync service in the frontend

`SCREEN_EVENT_MAP: { readonly [Type in ScreenEventType]: EventRule }` uses `Rule`, `applyRule` and the target helpers
of `invalidation.ts`, so a new event type without a rule does not compile. `ScreenEventSync` applies it to every
event and shows the toast: a rule may declare a notice, and the toast shows when the event is not `byYou`, a
refreshed read has an observer on screen, and the refetched data changed (structural sharing keeps an unchanged
result identical). One toast per entity per 2 s, so `ZAAK` + `ZAAK_ROLLEN` + `ZAAK_TAKEN` give one message.
`BatchProcessService` reads the event stream for batch progress; that is the only consumer outside the map.

### 8. A flag, and two releases for the old protocol

`WEBSOCKET_ROUTED_DELIVERY` (default off) switches `ScreenEventObserver` from the subscription registry to the
routed delivery. While it is on, `CREATE` and `DELETE` are ignored, so an old frontend in a tab that was not reloaded
still receives what the new routing sends; the events stay compatible because the payload only gains fields. Layer 11
turns the flag on by default, because from then on the frontend stops subscribing. The subscription code and the
flag go one release later.

### 9. One stack

Each layer is one pull request with `Solves PZ-13397` and leaves main working:
openspec, connection registry, event origin, client id header, event audience, routed delivery, echo correlation,
all events, `ZOEKINDEX`, screen event map, zaak view, taak and document views, toolbar/dashboard/beheer, live lists,
event source, remove subscriptions. Layers 11 to 13 remove listeners only after layer 10 runs the map beside them.

## Risks / Trade-offs

- **A wrong audience leaks or hides events** → the rule reuses `lezen`; rego tests mirror `zaak-rechten_test.rego`;
  itests cover a user without access and a zaakspecifiek geautoriseerde zaak.
- **OPA load: one call per event** → counters per event type and per descriptor source (producer or Open Zaak read)
  in the routed delivery layer; measured in TEST before the flag goes on in production.
- **Solr commit rate** → the 500 ms debounce bounds it to two soft commits per second; measured in TEST.
- **More events per user** → every reader gets every event it may read, but an event without an active query only
  marks reads stale; structural sharing makes an identical refetch invisible.
- **A tab that loses its connection misses events** → on reconnect `ScreenEventSync` invalidates the active reads,
  as the current reconnect does. SSE with `Last-Event-ID` can replay later.
- **Itests that listen on the websocket now receive every event** → `WebSocketTestListener` filters on type and id.

## Migration Plan

1. Layers 1 to 10 land with the flag off by default; behaviour stays as today except for more events, fewer false
   toasts and the map running beside the listeners.
2. The flag goes on in TEST and the counters are checked.
3. Layer 11 turns the flag on by default, because from layer 11 on the frontend no longer subscribes. From then on a
   rollback is a revert, not the flag.
4. Layers 12 to 15 remove the remaining listeners and the listener API.
5. Layer 16 removes the flag and the subscription code one release after layer 11 is in production.

## Open Questions

- The final names of the new event types (provisional above).
- Whether phase 6 of the audit (PZ-13399, `x-invalidates`) is still needed; this change replaces most of it.
