---
status: accepted
date: 2026-12-01
decision-makers: Team Genève
tags: [server-sent-events, frontend, backend, architecture]
---

# Send screen events as server-sent events

## Context and Problem Statement

ZAC sends screen events over a websocket. Since [ADR 0023](0023-send-every-screen-event-to-the-connections-that-may-read-it.md)
the client sends nothing on that connection: the protocol is one-way. The websocket is a separate endpoint outside the
REST API, with its own handshake interceptor, close codes and a proxy location that upgrades the connection. Which
transport should carry the screen events ([PZ-13666](https://dimpact.atlassian.net/browse/PZ-13666))?

## Decision Drivers

* The screen events go one way, from ZAC to the browser
* The stream is secured like a REST call, through the HTTP session and `RequestAuthorizationFilter`
* A client that may have missed an event reads everything again (ADR 0024), whatever the transport
* The per-replica state stays behind `ScreenEventConnection` and `ScreenEventConnectionRegistry`

## Considered Options

* Keep the websocket
* Server-sent events with JAX-RS SSE and a native `EventSource`
* Server-sent events read with `fetch` and a stream parser

## Decision Outcome

Chosen option: "Server-sent events with JAX-RS SSE and a native `EventSource`", because it fits the one-way protocol
and needs the least code of its own.

`GET /rest/screen-events?tabId=` streams the events of one browser tab. A screen event is an unnamed event; the
heartbeat (every 30 seconds) is the named event `heartbeat`. The stream is exempt from OIDC, like the websocket was,
and `RequestAuthorizationFilter` answers 403 without a logged-in user or read role, because an `EventSource` cannot
follow a login redirect.

The client uses the `EventSource` as the browser offers it. After a dropped stream the `EventSource` reconnects by
itself, after a random delay of 1 to 6 seconds that ZAC sets with `retry` when the stream opens, so that the tabs do
not all reconnect at once after a restart. Every `open` after the first makes the client read everything again
(ADR 0024). A resync and a sign-out only close the stream: after a sign-out, the reconnect gets a 403. Only when the
stream is refused, with a 403 or with a 5xx of a proxy while ZAC is down, does the `EventSource` give up; then the client
checks the login with a REST call and opens a new one. A login check that fails because ZAC does not answer is tried
again within a minute, so that a tab reads events again soon after ZAC is back. The wait before the login check
doubles, up to 5 minutes, only for a stream that is refused after a login check that succeeded. The client
also replaces a stream that received nothing for 75 seconds, because a connection that dies without closing never
reports an error. ZAC does not replay missed events with `Last-Event-ID`, because ADR 0024 reads everything again
instead of storing events per user.

### Consequences

* Good, because the stream goes through the same servlet filters, session and authorization as every REST call.
* Good, because the websocket endpoint, its handshake interceptor and the nginx upgrade location go away.
* Bad, because every servlet filter on `/*` must support async, which a new filter has to declare too.
* Bad, because an `EventSource` cannot send headers, so the tab id is a query parameter instead of `X-ZAC-Client-Id`.
* Good, because the browser reconnects a dropped stream; the client adds only the login check after a 403 and the
  silence check.
* Bad, because ZAC notices a client that went away only when a send to it fails; the heartbeat makes that happen
  within 30 seconds.
* Bad, because a browser opens at most six HTTP/1.1 connections per host, and every tab holds one stream: with six
  tabs open over HTTP/1.1, a seventh tab gets no stream and every REST call of the user waits. The websocket had no
  such limit. ZAC therefore requires HTTP/2 between the browser and the ingress, which multiplexes all streams and
  REST calls over one connection. The local kind stack serves HTTP/1.1, so it shows the limit with six tabs.
* Neutral, because the switch happens without a flag: a rollback is a revert, as with ADR 0023.

### Confirmation

`ArchitectureTest` checks that every `@WebFilter` of ZAC sets `asyncSupported = true`, because one synchronous filter in
front of the stream makes it fail. The integration tests read the stream with okhttp-sse and check the 403 without a
logged-in user.

## Pros and Cons of the Options

### Keep the websocket

* Good, because nothing changes.
* Bad, because a two-way protocol carries one-way traffic, outside the REST filters.

### Server-sent events with JAX-RS SSE and a native `EventSource`

* Good, because the browser parses the stream, and RESTEasy writes it.
* Bad, because an `EventSource` sends no headers and gives up for good after a 403.

### Server-sent events read with `fetch` and a stream parser

* Good, because the request can send `X-ZAC-Client-Id` like every REST call.
* Bad, because the client needs its own parser of the event stream.

## More Information

* [ADR 0023](0023-send-every-screen-event-to-the-connections-that-may-read-it.md) decides to which connections an
  event goes; that decision stays. This ADR replaces only its transport: the websocket on `/websocket` becomes the
  stream on `/rest/screen-events`. ADR 0023 named server-sent events as a later step.
* [ADR 0024](0024-let-a-client-that-may-have-missed-a-screen-event-read-everything-again.md) decides that a client that
  may have missed an event reads everything again, and that ZAC retries the audience of an event; that decision stays.
  This ADR replaces only its websocket mechanics: the close code `4000` becomes a closed stream that the `EventSource`
  reconnects, and the heartbeat frame becomes the `heartbeat` event. ADRs 0023 and 0024 stay accepted and are not
  changed, because the body of an accepted ADR is never changed.
