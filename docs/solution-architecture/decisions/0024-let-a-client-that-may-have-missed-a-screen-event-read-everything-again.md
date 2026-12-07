---
status: accepted
date: 2026-11-30
decision-makers: Team Genève
tags: [websocket, frontend, backend, caching, architecture]
---

# Let a client that may have missed a screen event read everything again

## Context and Problem Statement

Since [ADR 0023](0023-send-every-screen-event-to-the-connections-that-may-read-it.md) the frontend no longer reads
data again on every visit. A cached read changes only when a screen event arrives. A local stress test of
[PZ-13397](https://dimpact.atlassian.net/browse/PZ-13397) showed that events can go missing without a trace:

* When Open Zaak or OPA fails while ZAC determines the audience of an event, ZAC sends the event to nobody.
* When a connection dies without a close frame, the browser does not notice it, and the screens stay old until the
  `staleTime` ends.
* When a client stops reading, ZAC drops its events without a log line.

How does a screen stay correct when ZAC cannot deliver an event?

## Decision Drivers

* A screen never stays stale without a limit after a missed event
* A user never receives an event about a resource they may not read (ADR 0023)
* The fix does not need a server-side store of events per user

## Considered Options

* Store missed events per connection and send them again
* Send the event to every connection when its audience is unknown
* Retry, and when that fails, make the client read everything again

## Decision Outcome

Chosen option: "Retry, and when that fails, make the client read everything again", because it is the only option
that keeps the screens correct without a store per user and without sending an event to a user who may not read it.

* ZAC retries to determine the audience of an event a few times, with backoff, when Open Zaak or OPA fails
  temporarily: a connection failure, a timeout, a 429 or a 5xx answer. When it still fails, ZAC closes the open screen event connections with the close code `4000`.
* ZAC sends a heartbeat frame on every connection at a fixed interval. The client reconnects when it receives no
  frame for more than two intervals.
* After every reconnect, the client marks all cached reads stale and reads the visible ones again, because it may
  have missed events while it was not connected.
* ZAC closes a connection whose client does not read its events, instead of dropping them without a trace.

### Consequences

* Good, because every missed event ends in a reconnect, and every reconnect makes the screens correct again.
* Good, because the audience rule of ADR 0023 stays as it is: ZAC sends no event to a user who may not read it.
* Bad, because one failure to determine an audience makes every connected client read its visible data again. This
  only happens when Open Zaak or OPA fails for longer than the retries.
* Neutral, because the heartbeat frame is a small text message every 30 seconds per connection.

### Confirmation

Not checked automatically. Unit tests of the audience resolver, the heartbeat scheduler and the websocket service
cover the retry, the close code, the heartbeat and the reconnect.

## Pros and Cons of the Options

### Store missed events per connection and send them again

* Good, because the client reads only what changed.
* Bad, because ZAC needs a store of events per user, which must survive a restart and work with more replicas.
* Bad, because it does not help when ZAC cannot determine who may read the event.

### Send the event to every connection when its audience is unknown

* Good, because no reader misses the event.
* Bad, because users receive the resource ids of zaken they may not read, which ADR 0023 forbids.

### Retry, and when that fails, make the client read everything again

* Good, because it meets every decision driver.
* Bad, because a full refresh costs more reads than one event.

## More Information

* [ADR 0023](0023-send-every-screen-event-to-the-connections-that-may-read-it.md) decides to whom ZAC sends an event;
  this ADR decides what happens when that fails.
* OpenSpec change `openspec/changes/harden-realtime-screen-event-sync`.
