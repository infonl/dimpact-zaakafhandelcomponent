## 1. Layer openspec-realtime-sync: the change and the ADRs

- [x] 1.1 Proposal, design, specs and tasks of this change.
- [x] 1.2 ADR 0021 and its row in the index; ADR 0020 to `accepted`. Run `check-adrs.py --base origin/main`.

## 2. Layer connection-registry (backend)

- [ ] 2.1 A `Connection` interface (`user`, `tabId`, `send`) and a WebSocket implementation that reads the
  `LoggedInUser` from the `HttpSession` at delivery time.
- [ ] 2.2 `WebSocketServerEndPoint` registers a connection with the tab id from the handshake query parameter
  `clientId`; a connection without one gets a generated id. Unit tests.

## 3. Layer event-origin (backend)

- [ ] 3.1 A request filter that keeps `X-ZAC-Client-Id` in a request-scoped bean.
- [ ] 3.2 `ScreenEvent` gets `originTabId`; `EventingService` stamps it and `actorUsername` for events created in a
  request. `launchAsLoggedInUser` passes the actor on, not the tab. Unit tests.

## 4. Layer client-id-header (frontend)

- [ ] 4.1 A tab id per page load; the `X-ZAC-Client-Id` header on every REST call; the `clientId` query parameter
  on the websocket URL. Specs.

## 5. Layer event-audience (backend)

- [ ] 5.1 An access descriptor per event type (design decision 2), from the producer's zaak or a memoized Open Zaak
  read (10 s, cleared on `ZAAK_ROLLEN`).
- [ ] 5.2 `screen-event-ontvangers.rego` that evaluates `lezen` for a list of users, with rego tests that mirror
  `zaak-rechten_test.rego`; `PolicyService` method for one call per event. Unit tests.

## 6. Layer routed-delivery (backend)

- [ ] 6.1 The delivery rule: skip the origin tab, mark `byYou`, filter by audience; behind
  `WEBSOCKET_ROUTED_DELIVERY` (default off) in `charts/zac` and `.env.example`.
- [ ] 6.2 Ignore `CREATE` and `DELETE` while the flag is on. Counters per event type and descriptor source.
- [ ] 6.3 `WebSocketTestListener` filters on type and id; itests for a user without access, a zaakspecifiek
  geautoriseerde zaak, the origin tab and a second tab of the same user.

## 7. Layer echo-correlation (backend)

- [ ] 7.1 Record resource URL and action of ZAC's writes to Open Zaak with user and tab; one-shot match in
  `NotificationReceiver`, 15 s window, latency logged. Unit tests and an itest for the betrokkene case.

## 8. Layer all-events (backend)

- [ ] 8.1 New event types and producers for mail templates and koppelingen, referentietabellen, BPMN process
  definitions, zaakafhandelparameters and the SmartDocuments mapping, inbox and ontkoppelde documenten,
  productaanvragen, preferences and signalering settings; sent after commit. Unit tests.

## 9. Layer zoekindex-event (backend)

- [ ] 9.1 Debounced soft commit (500 ms) in the indexing service and the `ZOEKINDEX` event per object type to the
  union of the audiences. Unit tests and an itest.

## 10. Layer screen-event-map (frontend)

- [ ] 10.1 `SCREEN_EVENT_MAP`, exhaustive over `ScreenEventType`, with the target helpers of `invalidation.ts`.
- [ ] 10.2 `ScreenEventSync` applies it to every event and shows the central toast (not `byYou`, on screen, data
  changed, one per entity per 2 s). Runs beside the screen listeners. Specs.

## 11. Layer zaak-view (frontend)

- [ ] 11.1 Remove the listeners, the invalidation effect when it opens, the suspends, `refetchOnMount: "always"` and
  `LOAD_PER_VISIT` of zaak-view, zaak-taken and zaak-documenten. Specs.
- [ ] 11.2 Turn `WEBSOCKET_ROUTED_DELIVERY` on by default.

## 12. Layer taak-and-document-views (frontend)

- [ ] 12.1 Remove the listeners of taak-view (including the one-shot listener in `documentCreated`) and
  informatieobject-view. Specs.

## 13. Layer toolbar-dashboard-admin (frontend)

- [ ] 13.1 Remove the listeners of the toolbar, the dashboard cards (Q-43) and the Zaakafhandelparameters page
  (Q-31); the mail templates rule covers Q-37. Specs.

## 14. Layer live-lists (frontend)

- [ ] 14.1 The `ZOEKINDEX` rule for searches, werklijsten and dashboard cards; remove the `markStale` rule on the
  zoeken list and the commit call of the werkvoorraad after a batch. Specs.

## 15. Layer event-source (frontend)

- [ ] 15.1 `WebsocketService` becomes `ScreenEventSource` without listener API; `BatchProcessService` reads the
  stream; update the specs that mock `WebsocketService`.

## 16. Layer remove-subscriptions (backend)

- [ ] 16.1 Remove the flag, `SubscriptionType`, the decoder and the subscription multimap; `SessionRegistry` becomes
  the connection registry. One release after layer 11 is in production.
- [ ] 16.2 Archive this change.
