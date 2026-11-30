## Context

The stress report of PZ-13397 (8 agents, faults on Open Notificaties, Open Zaak, OPA, Solr, Keycloak and ZAC) is the
input. ADR 0023 decides to whom an event goes, ADR 0008 when ZAC sends the event of its own write, and ADR 0024 what
happens when ZAC cannot deliver an event.

## Decisions

- **Retry, then resync (ADR 0024).** The audience resolver throws `ScreenEventAudienceUnavailableException` on a
  temporary failure. Delivery tries again after 2, 8 and 20 seconds and then closes the connections that were open
  when the event arrived with code `4000`. Sending to everyone was rejected: it leaks resource ids.
- **Heartbeat as a text frame.** `{"heartbeat":true}` with `asyncRemote`, every 30 seconds. It replaces the ping,
  because Undertow writes a ping with a blocking call, and the browser cannot see pings. Old tabs ignore the frame,
  because it has no event type.
- **Echo by `aanmaakdatum`.** Open Zaak sets it at write time, so the delay of Open Notificaties no longer matters.
  Records live 10 minutes (configurable) and the store holds at most 10 000.
- **Direct events.** `NotificationEchoCorrelation.sendScreenEventsDirectly` marks the events of the writes inside it.
  It sends them after commit once a write was recorded; the echo then skips only those events. The event of an added
  document carries the zaakinformatieobject, which the document toast needs.
- **Readers.** `ZaakReadershipChanged` is a synchronous CDI event. Facts are remembered for 1 hour, at most 10 000
  zaken, so a `DELETED` event still has readers.
- **Bounded delivery.** WildFly `managed-executor-service=screen-events`: 8 core threads, 16 max, queue 10 000, abort
  when full. A rejected event is logged and counted.
- **OPA recovery.** A periodic check (30 s) and a missing rule redeploy the policies. `OpaReadinessHealthCheck` makes
  ZAC not ready meanwhile.
- **More replicas.** `ZaakFactsMemory`, `ScreenEventCoalescer`, `ScreenEventResync`, `RecordedWriteStore` and
  `ReceivedNotificationStore` are interfaces with one in-memory implementation, so that a shared channel can replace
  them. The chart does not forbid more replicas; that decision is for devops.

## Risks

- A long Open Zaak or OPA outage makes every client read its visible data again once per unroutable event burst.
- The search index retry set is in memory. A restart loses it; a reindex covers that.
- Not in this change: optimistic locking of zaak updates (last write wins; the edit form now shows the change),
  Keycloak lookups on writes, a refresh of the rollen of an open session, a shared channel between replicas, and the
  `DELETED` event of a document whose zaken are unknown.
