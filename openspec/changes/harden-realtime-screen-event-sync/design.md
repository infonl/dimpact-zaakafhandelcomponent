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
  The write is recorded at the `Date` header of the ZGW response, the clock on the side that sets `aanmaakdatum`; ZAC's
  clock is the fallback.
  Records live 10 minutes (configurable) and the store holds at most 10 000.
- **Direct events.** `NotificationEchoCorrelation.sendScreenEventsDirectly` marks the events of the writes inside it.
  It sends them after commit once a write was recorded; the echo then skips only those events. The event of an added
  document carries the zaakinformatieobject, which the document toast needs.
- **Readers.** `ZaakReadershipChanged` is a synchronous CDI event, fired before (`isAboutToChange`) and after a write
  that can take readers away, and after one that adds readers. Before the write, ZAC reads the facts of the zaak only
  when a websocket is connected and no current facts are remembered. Facts are remembered for 1 hour, at most 10 000
  zaken, so a `DELETED` event still has readers. At most 20 sets of readers before unrouted changes are kept per zaak.
  A 429 or 5xx answer of Open Zaak or OPA is temporary and leads to a retry.
- **Bounded delivery.** WildFly `managed-executor-service=screen-events`: 8 core threads, 16 max, queue 10 000, abort
  when full. A rejected event is logged and counted.
- **OPA recovery.** A periodic check (30 s) and a missing rule redeploy the policies. `OpaReadinessHealthCheck` reports
  the result of the last check, without a call to OPA, and makes ZAC not ready meanwhile. The liveness probe of the
  chart checks `/health/live` again, so an outage of OPA or Open Zaak does not restart ZAC.
- **Notifications.** `/rest/notificaties` answers 400 only for a body it cannot read or a missing field. A kanaal,
  resource or actie that ZAC does not handle gets 204. A repeated notification is ignored for 1 minute; one that arrives
  while the first is still handled gets 503, so that Open Notificaties delivers it again.
- **Sign-out.** Sign-out closes the websocket connections of its HTTP session with code 1008, then ends the session.
- **More replicas.** `ZaakFactsMemory`, `ScreenEventCoalescer`, `ScreenEventResync`, `RecordedWriteStore` and
  `ReceivedNotificationStore` are interfaces with one in-memory implementation, so that a shared channel can replace
  them. The chart does not forbid more replicas; that decision is for devops.

## Risks

- A long Open Zaak or OPA outage makes every client read its visible data again once per unroutable event burst.
- The search index retry set is in memory. A restart loses it; a reindex covers that.
- Not in this change: optimistic locking of zaak updates (last write wins; the edit form now shows the change),
  Keycloak lookups on writes, a refresh of the rollen of an open session, a shared channel between replicas, and the
  `DELETED` event of a document whose zaken are unknown.
