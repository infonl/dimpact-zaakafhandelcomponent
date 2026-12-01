---
status: proposed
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
heartbeat (every 30 seconds) and `signed-out` are named events. The stream is exempt from OIDC, like the websocket was,
and `RequestAuthorizationFilter` answers 403 without a logged-in user or read role, because an `EventSource` cannot
follow a login redirect. A resync of ADR 0024 closes the stream instead of sending close code 4000; a sign-out sends
`signed-out` before it closes the stream, instead of close code 1008. The client closes the `EventSource` after every
error and reconnects itself, so that it keeps the growing delay, the login check and the reread of ADR 0024.

### Consequences

* Good, because the stream goes through the same servlet filters, session and authorization as every REST call.
* Good, because the websocket endpoint, its handshake interceptor and the nginx upgrade location go away.
* Bad, because every servlet filter on `/*` must support async, which a new filter has to declare too.
* Bad, because an `EventSource` cannot send headers, so the tab id is a query parameter instead of `X-ZAC-Client-Id`.
* Bad, because ZAC notices a client that went away only when a send to it fails; the heartbeat makes that happen
  within 30 seconds.
* Neutral, because a browser opens at most six HTTP/1.1 connections per host, and every tab holds one stream. HTTP/2
  between the browser and the ingress removes that limit; the websocket had no such limit.
* Neutral, because the switch happens without a flag: a rollback is a revert, as with ADR 0023.

### Confirmation

Not checked automatically. The integration tests read the stream with okhttp-sse and check the 403 without a
logged-in user.

## Pros and Cons of the Options

### Keep the websocket

* Good, because nothing changes.
* Bad, because a two-way protocol carries one-way traffic, outside the REST filters.

### Server-sent events with JAX-RS SSE and a native `EventSource`

* Good, because the browser parses the stream, and RESTEasy writes it.
* Bad, because an `EventSource` sends no headers and reconnects on its own, which the client has to switch off.

### Server-sent events read with `fetch` and a stream parser

* Good, because the request can send `X-ZAC-Client-Id` like every REST call.
* Bad, because the client needs its own parser of the event stream.

## More Information

* [ADR 0023](0023-send-every-screen-event-to-the-connections-that-may-read-it.md) decides to which connections an
  event goes; this ADR decides the transport. ADR 0023 named server-sent events as a later step.
* [ADR 0024](0024-let-a-client-that-may-have-missed-a-screen-event-read-everything-again.md) stays as it is; this ADR
  replaces its close codes and heartbeat frame with a closed stream, `signed-out` and the `heartbeat` event.
