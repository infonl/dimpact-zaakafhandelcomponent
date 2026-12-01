## Why

A local stress and fault test of the realtime screen events of
[PZ-13397](https://dimpact.atlassian.net/browse/PZ-13397) (8 test agents, about 111 000 deliveries, 12 fault runs)
found 10 broken and 34 weak points. No event reached a user who may not read it, but events went missing without a
trace, came late, or named the wrong actor:

- When Open Zaak or OPA failed while ZAC determined the audience of an event, ZAC sent the event to nobody.
- A deleted zaak sent its event to nobody. Ending a zaak closed its taken without a `TAAK` event.
- For 10 seconds after a change of the zaakspecifiek geautoriseerde medewerkers, events went to the old readers.
- When Open Notificaties delivered later than 15 seconds, a user got a toast about their own change.
- Changes made in ZAC reached other screens only through Open Notificaties: 3 to 14 seconds.
- A client that stopped reading delayed the heartbeat of every connection. A dead connection was not detected.
- After an OPA restart every write failed until a manual ZAC restart, while ZAC stayed ready.
- A change made while Solr was down was never indexed again.
- The delivery executor had no bound, and the OPA and ZGW clients had no timeout.
- The frontend maps missed reads, the lint rule had 32 bypasses, and two forms kept stale data.

## What Changes

- **No silent loss.** A temporary failure to determine the audience is retried. When the retries fail, ZAC closes
  the connections with code `4000`, so the clients reconnect and read their visible data again (ADR 0024).
- **Liveness.** ZAC sends a heartbeat frame every 30 seconds without blocking. A client that receives nothing for
  75 seconds reconnects. Every reconnect makes the client read its visible data again. A client that does not read
  is closed.
- **Readers stay exact.** A write that changes who may read a zaak clears the remembered facts of that zaak at once.
  Zaak and rol events go to the readers before and after the change. A deleted zaak goes to its last known readers.
- **Direct events for ZAC's own writes (ADR 0008).** A zaak update, toekennen, vrijgeven and a document write send
  their screen events after commit. The notification echo keeps its other effects but does not send them again.
- **Echo matching by creation time.** A notification matches a recorded write by its `aanmaakdatum`, not by its
  arrival time. The writing tab does not receive the echo.
- **Missing events.** A taak that ends in any way sends `TAAK` and `ZAAK_TAKEN`. A besluit sends `ZAAK_BESLUITEN` for
  its zaak. A bulk reindex sends `ZOEKINDEX`. Catalogue changes send `ZAAKTYPE_CONFIGURATIES`.
- **Recovery.** ZAC deploys the OPA policies again when they are missing and is not ready until they are there. ZAC
  indexes again what failed while Solr was down. OPA and ZGW clients have timeouts.
- **Bounds.** Screen events run on a bounded executor. Identical events within 250 ms are coalesced. `ZOEKINDEX`
  backs off to one per 3 seconds while changes keep coming. Echo records and received notifications are bounded.
- **Frontend.** `READ_POLICY` makes a decision for every GET path. The maps share their targets. The lint rule
  closes its bypasses. The taak form and the zaak edit form show a change by another user instead of hiding it.
- **Privacy.** Events no longer carry `actorUsername`. A user without a read role gets no connection. Sign-out closes the
  connections of its HTTP session and ends that session.

## Capabilities

### Modified Capabilities
- `realtime-screen-events`

## Impact

- Backend: websocket audience, delivery and transport, notification receiver, search index, policies, Flowable.
- Frontend: websocket service, screen event sync, the two maps, `READ_POLICY`, the lint rule, taak and zaak forms.
- API: `ScreenEvent` loses `actorUsername`. `/rest/notificaties` reads its body itself and returns 400 for a bad body.
- Configuration: WildFly executor `screen-events`, MicroProfile REST client timeouts, optional
  `NOTIFICATION_ECHO_RECORD_LIFETIME_SECONDS`.
- More replicas: the remembered facts, the coalescer, the resync, the echo records and the received notifications
  are behind interfaces with one in-memory implementation. A shared channel is still needed before ZAC runs with more
  than one replica; this is to be agreed with devops.
