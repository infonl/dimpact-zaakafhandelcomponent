## Context

The flow when a user assigns a zaak to themselves in ZAC:

1. `ZaakAssignAndReleaseRestService` (*Ken aan mij toe* from the werkvoorraad, or toekennen on the zaakdetailpagina)
   calls `ZaakService.assignZaak`; `changeBehandelaar` creates the behandelaar rol with `ZrcClientService.createRol`.
2. `ZgwWriteRecordingFilter` records that write with the logged-in user in `NotificationEchoCorrelation`
   (`InMemoryRecordedWriteStore`, kept for `NOTIFICATION_ECHO_RECORD_LIFETIME_SECONDS`, default 600 s). System users
   are not recorded.
3. Open Notificaties sends the notification "rol created" to `NotificationReceiver.handleNotification`.
4. `handleSignaleringen` calls `getSignaleringEvents`, which maps `ROL` + `CREATE` to a `ZAAK_OP_NAAM`
   `SignaleringEvent` **without actor**.
5. `SignaleringEventObserver.handle` calls `SignaleringService.isNecessary(signalering, event.actor)`. That check
   already drops a user signalering whose target is the actor, but with no actor it lets everything through, so the
   signalering is stored and mailed.
6. Only later does `handleWebsockets` call `NotificationEchoCorrelation.matchNotification` and give the actor to the
   screen events. `matchNotification` removes the write it matches, so it matches only once.

Taken already get an actor: ZAC fires `TAAK_OP_NAAM` itself with the logged-in user.

## Goals / Non-Goals

**Goals:**
- No `ZAAK_OP_NAAM` signalering (dashboard or mail) when the medewerker who becomes behandelaar made the write in ZAC.
- No extra call to Open Zaak.
- Keep today's behaviour when the write is not ZAC's or is no longer known.

**Non-Goals:**
- `ZAAK_DOCUMENT_TOEGEVOEGD` and the other signalering types: their events stay without actor (not in the story).
- Signaleringen for a group.
- Removing `ZAAK_OP_NAAM` signaleringen that users already got for self-assignment before this change.
- Attribution across more than one ZAC replica; see Risks.

## Decisions

### Match the notification once and pass the write on

`handleNotification` calls `matchNotification` once, before the handlers, and passes the result to
`handleSignaleringen` and `handleWebsockets`. `handleWebsockets` no longer matches itself. Matching twice is not
possible, because the first match removes the write from the store, and `handleSignaleringen` runs first.

The match gets its own try/catch: when it fails, ZAC logs a warning and handles the notification without a write.
Today a failing match only stops the screen events, inside the try/catch of `handleWebsockets`; with its own
try/catch a failure still stops nothing but the actor, and indexing and the other handlers run as before.

Alternatives considered:
- *Read the audit trail of the zaak in Open Zaak and take the `gebruikersId` of the rol creation.* Rejected: an extra
  call per assignment that fetches the whole, unpaged audit trail of the zaak, while ZAC already holds the answer.
- *Fire the `ZAAK_OP_NAAM` signalering from the assign paths in ZAC, as for taken.* Rejected: it moves the whole flow,
  needs a change in each assign path, and assignments by other applications would then need a second route.
- *Match again in `handleSignaleringen`.* Not possible, see above.
- *A second, non-removing lookup for `handleSignaleringen`.* Rejected: the matching logic would exist twice, and
  another notification could take the write between the lookup and the match.
- *Match without a try/catch, so that a failure fails the whole notification.* Rejected: a missing actor must not
  stop indexing and the other effects of the notification.

### Only the ZAAK_OP_NAAM event gets the actor

`getSignaleringEvents` gets the actor's username as an extra parameter and uses it only for the `ZAAK_OP_NAAM` event
of a created rol. The `ZAAK_DOCUMENT_TOEGEVOEGD` event keeps no actor, so a behandelaar who adds a document to their
own zaak still gets that signalering, as today. The decision on self-signalering stays in
`SignaleringService.isNecessary`, the same check that taken use; `SignaleringEventObserver` does not change.

`SignaleringEvent` takes the actor as `actorUsername: String?` instead of a `User`: the event already keeps only
`actor?.username`, and the receiver has only a username. The factory functions in `SignaleringEventUtil.kt` pass
`user?.username`. Building a `User` with only a username in the receiver was rejected: it would pose as a user read
from the identity service.

### Unknown actor keeps the signalering

Without a matching write the event has no actor and the signalering is created as before. A missed suppression is a
harmless extra signalering; a wrong suppression would hide a zaak someone else put on the user's name.

### Consequence: creating a zaak on your own name and verdelen to yourself

Creating a zaak in ZAC with yourself as behandelaar, and *Verdelen* zaken to yourself in the werkvoorraad
(`ZaakService.assignZaken`), write the behandelaar rol as the logged-in user too, so they no longer give a
`ZAAK_OP_NAAM` signalering either. This is the same rule as the story (you did it yourself), matches taken, and is
recorded as scenarios in the spec. Existing integration tests that create a zaak on the name of the test user itself and expect the
signalering must let another user create or assign the zaak.

## Risks / Trade-offs

- [The write is kept in the memory of one ZAC instance] → With more than one replica, or a notification that arrives
  after the record lifetime, there is no match and the user gets the signalering as today. The chart already runs one
  replica for this reason (`replicaCount` in `charts/zac/values.yaml`).
- [Integration tests that send the notification themselves] → The match needs the `aanmaakdatum` of the notification
  within `MATCH_TOLERANCE` (5 s) of the write. Open Notificaties does not run in the integration test stack, so no
  other notification takes the write first; the test sends its notification right after the assignment. The
  contrasting scenario (assigned by another user) shows that the test does not pass merely because no match happened.

## Migration Plan

No data migration. Deploy as a normal release; rollback restores the old behaviour.
