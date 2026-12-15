## Why

A behandelaar who assigns a zaak to themselves gets a `ZAAK_OP_NAAM` signalering ("Er is een zaak op uw naam
gezet"): on the dashboard card *Recent aan mij toegewezen zaken*, and by mail when they turned on mail for that
type. The signalering is meant for a zaak that someone else put on their name, so this one is noise. Taken
already work this way: assigning a taak to yourself gives no signalering. Story: PZ-12710.

The cause is that ZAC creates the `ZAAK_OP_NAAM` signalering from the Open Notificaties notification that a rol
was created, and gives the signalering event no actor. The existing check "the actor is not signalled about their
own action" (`SignaleringService.isNecessary`) therefore never applies to zaken. ZAC does know the actor: since
`NotificationEchoCorrelation` it records which user made each write to Open Zaak and matches the notification about
it, but only the screen events use that match.

## What Changes

- When ZAC handles a notification, it matches it once with the write that ZAC recorded, and gives the user of that
  write to both the signaleringen and the screen events.
- The `ZAAK_OP_NAAM` signalering event of a created rol gets that user as actor. When the actor is the medewerker who
  becomes behandelaar, ZAC creates no signalering: nothing is stored for the dashboard and no mail is sent. This
  applies to every way a user assigns a zaak to themselves in ZAC, among them *Ken aan mij toe* in the zaken
  werkvoorraad and assigning on the zaakdetailpagina.
- When no recorded write matches (a rol created by another application or by system work, or a notification that
  arrives after the write is no longer kept), the event has no actor and ZAC signals the medewerker as before.
- `ZAAK_DOCUMENT_TOEGEVOEGD` and the other signalering types keep an event without actor, so their behaviour does not
  change. Signaleringen for a group do not change.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `dashboard-signaleringen`: adds the requirement that a user who assigns a zaak to themselves gets no
  `ZAAK_OP_NAAM` signalering, so *Recent aan mij toegewezen zaken* does not list it and no mail is sent.

## Impact

- Backend: `NotificationReceiver` (match once, pass the actor on), `getSignaleringEvents` in
  `SignaleringEventUtil.kt` (actor for the `ZAAK_OP_NAAM` event). `SignaleringEventObserver` and
  `SignaleringService.isNecessary` stay as they are.
- No extra call to Open Zaak or another API. No REST API, database, frontend or configuration change. The scripts in
  `scripts/test-data/` are not affected.
- Tests: unit tests of `getSignaleringEvents` and `NotificationReceiver`, a new integration test for self-assignment
  (subtask PZ-12712), and existing integration tests that create a zaak on the name of the test user itself and
  expect a `ZAAK_OP_NAAM` signalering.
