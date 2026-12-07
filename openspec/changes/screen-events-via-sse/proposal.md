## Why

ZAC sends screen events over a websocket, but since the routed delivery of `realtime-screen-event-sync` the client
sends nothing on it: the protocol is one-way. A websocket is a separate endpoint outside the REST API, with its own
handshake, close codes and a proxy location that upgrades the connection. Server-sent events carry one-way traffic over
plain HTTP, through the same filters and session as every REST call ([PZ-13666](https://dimpact.atlassian.net/browse/PZ-13666)).

## What Changes

- `GET /rest/screen-events?tabId=` streams the screen events of one browser tab as server-sent events (JAX-RS SSE).
  A screen event is an unnamed event; `heartbeat` (every 30 seconds) is a named event. When the stream opens, ZAC
  sets a random `retry` of 1 to 6 seconds.
- The stream is exempt from OIDC; `RequestAuthorizationFilter` answers 403 without a logged-in user or read role,
  because an `EventSource` cannot follow a login redirect.
- A resync and a sign-out close the stream instead of sending close code `4000` or `1008`. A failed send or an undelivered heartbeat closes the stream.
- The frontend lets its native `EventSource` reconnect a dropped stream and reads everything again on every `open`
  after the first. Only after a 403, when the `EventSource` gives up, it checks the login and opens a new one. It
  replaces a stream that received nothing for 75 seconds.
- **BREAKING** for deployments: the `/websocket` endpoint and its nginx location are gone; the chart proxies
  `/rest/screen-events` without buffering. A tab that still runs the old frontend reconnects to `/websocket` in vain
  until it is reloaded.
- ADR 0029 records the decision.

## Capabilities

### Modified Capabilities
- `realtime-screen-events`: the transport of screen events, the close codes and the heartbeat frame become a
  server-sent event stream and the `heartbeat` event.

## Impact

- Backend: `nl.info.zac.screenevent` (`ScreenEventStreamRestService`, `SseScreenEventConnection`,
  `ScreenEventConnectionRegistry`, `ScreenEventHeartbeatScheduler`), `RequestAuthorizationFilter`, the servlet filters
  (async), `web.xml`.
- Frontend: `ScreenEventStreamService` replaces `WebsocketService`.
- Chart 1.0.419: nginx location `/rest/screen-events`.
- This change modifies requirements that `harden-realtime-screen-event-sync` adds or modifies; archive that change
  first.
