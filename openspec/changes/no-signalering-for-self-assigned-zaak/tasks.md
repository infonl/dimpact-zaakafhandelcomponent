## 1. Backend

- [ ] 1.1 In `NotificationReceiver.handleNotification`, call `NotificationEchoCorrelation.matchNotification` once and pass the matched write to `handleSignaleringen` and `handleWebsockets`; remove the match from `handleWebsockets`; give the match its own try/catch that logs a warning and continues without a write
- [ ] 1.2 Give `getSignaleringEvents` (`SignaleringEventUtil.kt`) the username of the matched write and set it as actor of the `ZAAK_OP_NAAM` event of a created rol only; the `ZAAK_DOCUMENT_TOEGEVOEGD` event keeps no actor
- [ ] 1.3 Let `SignaleringEvent` take `actorUsername: String?` instead of a `User`; the factory functions in `SignaleringEventUtil.kt` pass `user?.username`
- [ ] 1.4 Leave `SignaleringEventObserver` and `SignaleringService.isNecessary` unchanged; check that `isNecessary` drops the signalering when the actor is the medewerker

## 2. Unit tests

- [ ] 2.1 `SignaleringEventUtilTest`: a created rol with an actor gives a `ZAAK_OP_NAAM` event with that actor; without an actor, one without; a created zaakinformatieobject gives a `ZAAK_DOCUMENT_TOEGEVOEGD` event without actor, also when an actor is given
- [ ] 2.2 `NotificationReceiverTest`: a notification is matched once, and the user of the matched write reaches both the signalering events and the screen events; when the match fails, the notification is still handled, without actor
- [ ] 2.3 `SignaleringEventObserverTest`: check that the existing scenario "a behandelaar rol for a medewerker who caused the event themselves" covers the suppression; add nothing when it does

## 3. Integration tests (PZ-12712)

- [ ] 3.1 In `SignaleringRestServiceTest`, with dashboard and mail on for `ZAAK_OP_NAAM`: a behandelaar assigns a zaak to themselves via `PUT zaken/lijst/toekennen/mij`, the rol notification is sent right after, then `signaleringen/zaken/ZAAK_OP_NAAM` does not list the zaak and no mail is received
- [ ] 3.2 Keep the contrasting scenario that a zaak assigned to the behandelaar by another user gives a signalering and a mail
- [ ] 3.3 Let another user create or assign the zaak in the existing integration tests that create a zaak on the name of the test user itself and expect a `ZAAK_OP_NAAM` signalering: `SignaleringRestServiceTest` ("A logged-in behandelaar and a newly created zaak assigned to this user"), `SignaleringRestServiceRolDestroyTest`, and `WebSocketServerEndPointTest` ("Receiving the screen events of signaleringen on a websocket")

## 4. Verify

- [ ] 4.1 Run `./gradlew spotlessApply detektApply`, then `./gradlew detekt` and the changed unit test classes until green
- [ ] 4.2 Run the changed integration test classes
- [ ] 4.3 Test locally: *Ken aan mij toe* in the werkvoorraad and toekennen on the zaakdetailpagina give no signalering on the dashboard and no mail; assigning to another user still does
