## 1. Delivery

- [x] 1.1 Retry a temporary audience failure and close the connections with code 4000 after the last try
- [x] 1.2 Clear remembered facts on `ZaakReadershipChanged`; route zaak and rol events to readers before and after
- [x] 1.3 Route a `DELETED` zaak event to the last known readers
- [x] 1.4 Bounded `screen-events` executor, rejected and pending counts
- [x] 1.5 Coalesce identical events within 250 ms; events for everyone only to users with a read role
- [x] 1.6 Stop sending `actorUsername`

## 2. Transport

- [x] 2.1 Non-blocking heartbeat text frame; close a client that does not read or fails a send
- [x] 2.2 Deny the websocket to a user without a read role; end the HTTP session on sign-out
- [x] 2.3 Client liveness watchdog; read the visible data again after every reconnect

## 3. Notifications

- [x] 3.1 Match echoes by `aanmaakdatum`; bounded record store; the writing tab does not receive its echo
- [x] 3.2 Send the events of zaak, rol and document writes directly; the echo does not send them again
- [x] 3.3 Return 400 for a bad notification body; ignore a repeated notification for 1 minute
- [x] 3.4 `ZAAK_BESLUITEN` for the zaak of a besluit; `ZAAKTYPE_CONFIGURATIES` for catalogue changes

## 4. Platform

- [x] 4.1 `TAAK` and `ZAAK_TAKEN` when a taak ends in any way
- [x] 4.2 Signaleringen and BPMN delegates send after commit
- [x] 4.3 Index again what failed while Solr was down; `ZOEKINDEX` back-off and after a bulk reindex
- [x] 4.4 Redeploy missing OPA policies; OPA readiness check; OPA and ZGW client timeouts
- [x] 4.5 Document in the chart that more replicas need a shared channel

## 5. Frontend

- [x] 5.1 Shared targets for write and event rules; dashboard signaleringen on `ZOEKINDEX`; mailtemplate detail
- [x] 5.2 `READ_POLICY` for every GET path
- [x] 5.3 Close the bypasses of `cache-invalidation-only-in-maps`
- [x] 5.4 Document toast without the `hasChanged` gate
- [x] 5.5 Taak form and zaak edit form show a change by another user

## 6. Verification

- [ ] 6.1 Unit tests, detekt, lint and the type check pass
- [ ] 6.2 Integration tests pass
- [ ] 6.3 The stress and fault tests run again against the local kind stack
