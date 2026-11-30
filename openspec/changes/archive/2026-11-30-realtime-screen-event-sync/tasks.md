## 1. Layer openspec-realtime-sync: the change and the ADRs

- [x] 1.1 Proposal, design, specs and tasks of this change.
- [x] 1.2 ADR 0023 and its row in the index; ADR 0020 to `accepted`. Run `check-adrs.py --base origin/main`.

## 2. Layer: the user and tab of every connection and request

- [x] 2.1 A `Connection` interface (`user`, `tabId`, `send`), its WebSocket implementation and registry; the tab id
  from the handshake parameter `clientId`.
- [x] 2.2 `X-ZAC-Client-Id` in a request-scoped bean; `EventingService` stamps origin and actor.
- [x] 2.3 Frontend: a tab id per page load, the header on every request to ZAC, the `clientId` parameter.

## 3. Layer: audience and routed delivery

- [x] 3.1 `screen-event-ontvangers.rego` with rego tests; the audience per event type, from the producer's facts or
  a memoized Open Zaak read.
- [x] 3.2 Routed delivery: skip the origin tab, mark `byYou`, filter by audience; counters.
- [x] 3.3 Remove `SessionRegistry`, `SubscriptionType` and its decoder; the endpoint ignores messages; the frontend
  stops sending subscription messages.
- [x] 3.4 Websocket integration tests filter on type and id, and cover a user without access and the origin tab.

## 4. Layer: echoes, every write, ZOEKINDEX

- [x] 4.1 One-shot match of a notification on the resource URL ZAC wrote (15 s window).
- [x] 4.2 New event types and producers, sent after commit.
- [x] 4.3 Debounced soft commit and the `ZOEKINDEX` event.

## 5. Layer: the frontend

- [x] 5.1 `SCREEN_EVENT_MAP` and `ScreenEventSync` with the central toast.
- [x] 5.2 Remove every screen listener, the suspends and the invalidation on opening a zaak.
- [x] 5.3 `BatchProcessService` on the stream; lists on `ZOEKINDEX`; `WebsocketService` as a transport.
- [x] 5.5 `LOAD_PER_VISIT` only for the one-off reads no event or write can keep current; remove the commit endpoint
  of the search index and its frontend service.
- [x] 5.4 Archive this change once the stack is merged.
