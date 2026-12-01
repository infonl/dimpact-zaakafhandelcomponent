---
status: accepted
date: 2026-11-29
decision-makers: Team Genève
tags: [websocket, frontend, backend, caching, authorization, architecture]
---

# Send every screen event to the connections that may read it

## Context and Problem Statement

ZAC updates the frontend cache for changes by others through websocket screen events. A screen receives an event
only after it subscribed to the event type and resource id, and each screen decides on its own what an event
invalidates. Reads that no open screen subscribed to stay stale for their whole `staleTime`, listeners outlive their
screen, and the server lets any session subscribe to any resource, including another user's signaleringen. A user
also gets a toast about their own change when its notification echo arrives. How does every cached read follow
the changes it may see, without leaking events to users who may not read them
([PZ-13397](https://dimpact.atlassian.net/browse/PZ-13397))?

## Decision Drivers

* A cached read follows a change also when no screen shows it
* A user never receives an event about a resource they may not read
* A tab does not read again what its own write already refreshed, and the user's other tabs stay in sync
* One place in the frontend decides what an event invalidates, as `INVALIDATION_MAP` does for writes (ADR 0020)
* A later move to server-sent events replaces only the connection layer

## Considered Options

* Keep per-screen subscriptions and check rights when a client subscribes
* Send every event to every connection and filter in the client
* Send every event to the connections whose user may read it, with no subscriptions

## Decision Outcome

Chosen option: "Send every event to the connections whose user may read it, with no subscriptions", because it is
the only option that keeps every cached read in sync and sends no event to a user who may not read it.

A connection knows its user and its browser tab. Per event ZAC determines the audience once, with one OPA call that
reuses the `lezen` rules of the zaak, taak and document policies. Configuration events go to every connection,
personal events to their user, batch progress to the user who started the batch. Every REST call sends its tab id in
`X-ZAC-Client-Id`; an event created during that request is not sent to that tab and is marked `byYou` for the user's
other tabs. In the frontend one exhaustive `SCREEN_EVENT_MAP` over `ScreenEventType`, with the rules and target
helpers of `INVALIDATION_MAP`, turns every event into cache invalidation and decides on the change toast. Screens do
not subscribe. The OpenSpec change `realtime-screen-event-sync` describes the design and the layers.

### Consequences

* Good, because a read that no screen shows is marked stale, so the next screen that opens reads it again.
* Good, because the server checks read access for every event; today it checks nothing.
* Good, because the protocol becomes one-way, which is what server-sent events provide.
* Good, because a new event type without a rule in `SCREEN_EVENT_MAP` does not compile.
* Bad, because every event costs one OPA call for its whole audience, and sometimes a read of the zaak from Open Zaak.
  Delivery runs on an executor of its own, so these calls do not delay signaleringen and jobs.
* Bad, because ZAC now soft-commits the search index itself, at most twice per second, so that a list reads the change
  when the `ZOEKINDEX` event arrives.
* Neutral, because `ZOEKINDEX` names only the object type, no resource. When ZAC cannot tell who may read the indexed
  objects (a removed object, or more objects than fit in one OPA call) it goes to every connection; that reveals only
  that some object of that type changed.
* Neutral, because ZAC remembers its own writes to Open Zaak for 15 seconds, in memory, so that the notification echo
  of a write names the user who made it. The ZGW clients hand those writes to the notification package for this.
* Bad, because a user receives more events than before, also for reads no screen shows.
* Bad, because the connection registry stays in memory, so more than one replica needs a shared channel later.
* Bad, because the switch happens without a flag: the subscriptions go when routed delivery lands, so a rollback is a
  revert.

### Confirmation

Not checked automatically. Once `SCREEN_EVENT_MAP` exists, the TypeScript compiler enforces a rule for every event
type, and the integration tests of the routed delivery cover a user without read access.

## Pros and Cons of the Options

### Keep per-screen subscriptions and check rights when a client subscribes

* Good, because the protocol and the frontend stay as they are.
* Bad, because reads that no screen subscribed to stay stale (Q-31, Q-37).
* Bad, because every screen keeps its own listener code and can leak listeners (Q-43).
* Bad, because a rights check at subscribe time misses a rol that changes while the screen is open.

### Send every event to every connection and filter in the client

* Good, because the server needs no audience logic.
* Bad, because every user receives the resource ids of zaken and the usernames of actors they may not see.

### Send every event to the connections whose user may read it, with no subscriptions

* Good, because it meets every decision driver.
* Bad, because the audience needs an access descriptor per event and an OPA call per event.

## More Information

* [ADR 0008](0008-update-the-ui-without-waiting-for-notifications-on-zac-initiated-changes.md) decides when ZAC
  sends the event of a change it initiated; this ADR decides to whom.
* [ADR 0020](0020-declare-what-each-write-invalidates-in-one-exhaustive-map.md) covers writes in the same tab;
  this ADR covers changes by others and by the user's other tabs.
* OpenSpec change `openspec/changes/realtime-screen-event-sync`.
