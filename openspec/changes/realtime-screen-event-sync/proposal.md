## Why

The frontend caches its reads in TanStack Query. A write in the same browser tab invalidates what it changes through
the exhaustive `INVALIDATION_MAP` of
[ADR 0020](../../../docs/solution-architecture/decisions/0020-declare-what-each-write-invalidates-in-one-exhaustive-map.md).
Changes by others reach the cache only through websocket screen events, and only when a screen subscribed to them:

- Each screen subscribes itself and decides on its own which reads an event touches: the zaak view has six
  listeners and an invalidation effect when it opens, the taak view, document view, toolbar, dashboard cards and the
  Zaakafhandelparameters page each have their own. Some listeners outlive their screen (Q-43), and
  `removeListener` removes the server subscription also for other listeners on the same key.
- A read that no open screen subscribed to stays stale for its whole `staleTime`. The mail form can start from a
  template that is up to 5 minutes old (Q-37, #7362), and the Zaakafhandelparameters page can miss a new zaaktype
  version (Q-31, #7725).
- Any session can subscribe to any resource id, including another user's signaleringen. The server checks nothing.
- A user gets a "zaak is gewijzigd" toast about their own change when the notification echo arrives, because that
  event carries the functionele gebruiker of Open Notificaties as actor.
- Many writes send no event at all (mail templates, referentietabellen, BPMN process definitions, inbox lists,
  preferences, signalering settings), and lists from Solr only refresh on a timer or a notification.

Story: [PZ-13397](https://dimpact.atlassian.net/browse/PZ-13397), phase 4 of the query cache audit
([PZ-12280](https://dimpact.atlassian.net/browse/PZ-12280)). It builds on
[PZ-13284](https://dimpact.atlassian.net/browse/PZ-13284), which made the werkvoorraad follow ZAC's own events.

## What Changes

- **No subscriptions.** ZAC sends every screen event to every connection whose user may read the resource. A
  connection knows its user and its browser tab. The client sends nothing after it connects. `CREATE` and `DELETE`
  messages are ignored, and later removed.
- **Audience per event.** For each event ZAC determines once who may read the resource, with one OPA call for all
  connected users through a new rule that reuses `lezen` of the zaak, taak and document policies. Configuration
  events go to every connection. Personal events go only to that user, batch progress only to the user who started
  the batch.
- **Origin per event.** Every REST call sends the tab id in the `X-ZAC-Client-Id` header. Events created during that
  request carry the tab id and the user. ZAC does not send such an event to the tab that made the change, because
  `INVALIDATION_MAP` already refreshed it there, and marks it `byYou` for the user's other tabs.
- **Notification echoes keep their real actor.** When ZAC writes to Open Zaak for a user, it records the resource
  URL. The first notification for exactly that URL takes that user as actor, so the user's own change gives no toast.
- **Every write sends an event.** New event types for the writes that have none today.
- **Lists update live.** After indexing, ZAC commits Solr itself (debounced) and sends a `ZOEKINDEX` event with the
  object type, so open lists, werklijsten and dashboard cards read again.
- **One central map in the frontend.** `SCREEN_EVENT_MAP` sits next to `INVALIDATION_MAP`, is exhaustive over
  `ScreenEventType` and uses the same rules and target helpers. One `ScreenEventSync` service applies it and shows
  the change toast. All screen listeners, the suspends, the invalidation effect of the zaak view and
  `refetchOnMount: "always"` go. `LOAD_PER_VISIT` stays only for one-off reads that no event or write can keep
  current: the taak the taak view opens with, the plan item of a click on the action menu, the BPMN model download
  and the logged-in user check on reconnect.
- **Transport only.** `WebsocketService` becomes `ScreenEventSource`, a transport without listener API, so a later
  move to server-sent events replaces only the connection layer.
- **The standard, without a flag.** Routed delivery replaces the subscriptions in one step: the subscription code
  goes in the same layer, and the frontend stops sending subscription messages. ZAC ignores such a message from a
  tab that still runs an older frontend.

## Capabilities

### New Capabilities

- `realtime-screen-events`: which connections receive which screen event, how a connection knows its user and tab,
  how ZAC marks an event as the user's own, which writes send an event, the `ZOEKINDEX` event, and how the
  frontend turns every event into cache invalidation and a toast.

### Modified Capabilities

- `zaak-update-propagation`: *A user's own change is not announced back to them* now first relies on the origin of
  the event; *Search-backed screens keep their notification-driven refresh* becomes *Search-backed screens refresh
  when the search index shows the change*.
- `werkvoorraad-zaken-verdelen-vrijgeven`: *The batch ends on ZAC's final event* no longer commits the search index
  from the browser; the list reads again on the `ZOEKINDEX` event.

## Impact

- **Backend**: `websocket/*` (`SessionRegistry`, `WebSocketServerEndPoint`, `WebsocketHandshakeInterceptor`,
  `WebSocketSubscriptionMessageDecoder` and `SubscriptionType`, both removed, `ScreenEventObserver`, `ScreenEvent`), `EventingService`,
  `PolicyService` and a new `screen-event-ontvangers.rego`, the indexing service, and the services whose writes get
  a new event.
- **Frontend**: `websocket.service.ts` becomes `ScreenEventSource`; new `screen-event-map.ts` and
  `screen-event-sync.ts`; the tab id header in the HTTP client; 10 production files and the dashboard cards lose
  their listeners; 21 specs that mock `WebsocketService`.
- **REST**: `POST /rest/indexeren/commit-pending-changes-to-search-index` is removed; only the werkvoorraad called
  it.
- **Not affected**: other REST paths and payloads, `scripts/test-data` and the database.
- **ADRs**: new [ADR 0023](../../../docs/solution-architecture/decisions/0023-send-every-screen-event-to-the-connections-that-may-read-it.md);
  ADR 0020 is accepted with it. The change follows
  [ADR 0008](../../../docs/solution-architecture/decisions/0008-update-the-ui-without-waiting-for-notifications-on-zac-initiated-changes.md).
