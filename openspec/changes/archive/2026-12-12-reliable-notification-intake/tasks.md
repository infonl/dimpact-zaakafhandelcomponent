# Tasks

The groups land in the layers of the review stack in this order; one layer can hold more than one group. A group
lands its own tests and documentation.

## 1. Design (layer 1: OpenSpec change and ADR)

- [x] 1.1 Add ADR 0031 "Store a received notification before handling it, and retry each handler on its own" from
  `decisions/template.md`, with a row in the README index. Verify with `python3
  scripts/adr/check-adrs.py --base origin/main`.
- [x] 1.2 Validate this change with `openspec validate reliable-notification-intake --strict`.

## 2. Idempotent inbox and detached documents (PZ-13566)

- [x] 2.1 `InboxDocumentService.create` skips a UUID that already has an inbox document or an ontkoppeld document, and
  treats a unique-constraint race as "exists". Verify with unit tests for both skips and the race.
- [x] 2.2 Add an itest: a second `enkelvoudiginformatieobject create` gives `204` and one inbox document, and a late
  create of a detached document creates no inbox document. Verify with `./gradlew itest` on that class.

## 3. Notification parsing and unknown codes (PZ-13566)

- [x] 3.1 Add a lenient ISO 8601 date-time parser for `aanmaakdatum` and use it in the notification reader. Remove the
  `@JsonbDateFormat`. Verify with parameterised unit tests: 0, 3, 6 and 9 fraction digits, `Z`, `+01:00`, `+0100`,
  and rejection of a value without an offset.
- [x] 3.2 Add receiver tests for an unknown kanaal and an unknown actie (`204`, warning logged, no handler called).
  Verify with `./gradlew test --tests "*NotificationReceiverTest"`.

## 4. Robust nightly due-date job (PZ-13566)

- [x] 4.1 Make `ZaakTaskDueDateEmailNotificationService` `@Transactional(SUPPORTS)` at class level. Run each zaak and
  taak in a `try`: `NotFoundException` means skipped, any other exception means failed, and the job goes on. Add
  sent, skipped and failed counts to the completion log event. Verify by updating
  `ZaakTaskDueDateEmailNotificationServiceTest`: a deleted zaak is skipped, a failing item does not stop the job,
  and the counts are logged.
- [x] 4.2 Add an itest: a zaak deleted in Open Zaak but still in Solr does not stop the job, and the other e-mails
  arrive in GreenMail.

## 5. Change event and handler classes (PZ-13568, refactor)

- [x] 5.1 Add `ChangeEvent`, the `ChangeEventHandler` interface (`name`, `appliesTo`, `handle`, `runsAfter`) and the
  classic adapter `Notification → ChangeEvent`. Verify with unit tests for the adapter.
- [x] 5.2 Move each `handleXxx` of `NotificationReceiver` into its own handler class that throws instead of
  swallowing. Keep running them synchronously in the receiver for now, catching per handler. Verify that the moved
  `NotificationReceiverTest` cases pass per handler class.
- [x] 5.3 Indexing handler: list the taken before removing the zaak, and throw when removing fails. On a
  zaakinformatieobject `destroy`, reindex or remove the documents that the index links to the zaak. Verify with
  unit tests for the order (`verifyOrder`), the failure and the `destroy` cases, and with an itest for a detach
  done in Open Zaak.
- [x] 5.4 Productaanvraag: add `ProductaanvraagClaimRepository.release`, release the claim and rethrow when handling
  fails before the zaak is created, mark the claim done once the zaak exists (also when a later step fails), and treat
  a missing object as done. Update `openspec`-covered behaviour in
  `NotificationProductaanvraagIdempotencyTest` and the unit tests.
- [x] 5.5 Signalering e-mail once: add `signalering_mail_verzonden` (Flyway `V110`), key it on the resource and
  detail URLs of the `SignaleringEvent`, and use insert-if-absent before mailing (delete the row when sending fails). Verify with unit
  tests and an itest: the same `rol create` handled twice sends one e-mail.
- [x] 5.6 Add a test per handler that handles the same change event twice. Verify that every handler class has one.

## 6. Inbox table and worker (PZ-13568)

- [x] 6.1 Add Flyway `V111__ontvangen_notificatie.sql` with both tables and indexes, including the twin columns
  (`vorm`, `wijzigingssleutel`, `tweeling_van`) that group 8 uses, and the JPA-free
  `ReceivedNotificationRepository` with native statements: store-if-absent (reset on `MISLUKT`), claim one notification
  with `FOR UPDATE SKIP LOCKED` and a lease, record a handler result, finish, and remove expired rows. Verify with an
  itest against the real database through the worker (rows and states queried with `queryZacDatabase`).
- [x] 6.2 Add the classic identity (`urn:zac:notificaties:klassiek` + SHA-256) and make the receiver store and answer
  `204`. Remove `InMemoryReceivedNotificationStore`, `ReceivedNotificationStore`, `NotificationIdentity` and the
  `503` path. Verify with unit tests for the identity and the receiver.
- [x] 6.3 Add `NotificationProcessor`: a scheduled loop of 5 seconds plus a wake-up from the receiver, run as the
  system user per unit of work, with `runsAfter`, backoff `min(30 s · 2^(n−1), 1 h)`, the maximum number of
  attempts, a lease of 5 minutes, and a `SEVERE` log event when a notification fails for good. Verify with unit
  tests for the backoff, the maximum, `runsAfter`, a retry of only the failed handler, and lease expiry.
- [x] 6.4 Retention job in the same loop, hourly: remove `VERWERKT` notifications after 2 days, `MISLUKT` ones after
  `max(NOTIFICATION_FAILED_RETENTION_DAYS, 2)` days, and `signalering_mail_verzonden` rows after 2 days. Verify with
  unit tests and the itest of 6.1.
- [x] 6.5 Configuration: `NOTIFICATION_PROCESSING_MAX_ATTEMPTS` and `NOTIFICATION_FAILED_RETENTION_DAYS` in
  `.env.example`, `charts/zac/values.yaml`, `templates/config.yaml`, a helm unittest and the chart README. Verify
  with `helm unittest --strict charts/zac`.
- [x] 6.6 Itests: a duplicate delivery is handled once, a handler that fails while Solr is stopped is retried after
  Solr starts, and a restart of ZAC handles stored notifications. Update the itests that expected `503` or
  synchronous handling. `NotificationInboxTest` covers the duplicate delivery and a failed handler,
  `NotificationRecoveryTest` stops Solr and covers a notification that a stopped ZAC had claimed: its lease has
  expired, as after a restart. The test does not restart the ZAC pod, because a restart loses the JaCoCo coverage of
  the run and takes minutes; the worker reads only the database, so the row is all that a restart leaves.
- [ ] 6.7 Update `docs/solution-architecture` where notification handling is described, and set ADR 0031 to
  `accepted` if the team agrees. Done: the solution architecture. Open: the team's decision on ADR 0031.

## 7. Consumer OAS contract (PZ-13570)

- [x] 7.1 Vendor the VNG consumer OAS in `src/main/resources/api-specs/notificaties/` with its source and version, and
  add a models-only generate task, wired into `generateJavaClients`. Verify that `./gradlew generateJavaClients`
  generates `Notificatie`, `Fout` and `ValidatieFout`.
- [x] 7.2 The receiver fills the generated `Notificatie` and answers errors as `application/problem+json`
  (`ValidatieFout` with `invalid-params` per field, `Fout` for `403`, `415` and `500`). Remove `@Consumes`. Verify
  with unit tests per error case, including "body is not JSON".
- [x] 7.3 Add a name-bound response filter for `API-version: 1.0.0` on every response of the resource. Verify with a
  unit test of the filter and an itest that checks the header on `204`, `400` and `403`.
- [x] 7.4 Update `scripts/test-data` and `scripts/productaanvraag/notify.sh` if a payload or response changed, and run
  them against kind. No change needed: both send `application/json` with a valid body and expect `204`, which is
  unchanged.

## 8. CloudEvents (PZ-13570)

- [x] 8.1 Add the CloudEvent reader for structured and binary mode (batch mode answers `415`), mapping
  `type`/`data`/`time`, and deriving the resource URL from `dataref`, from `data.resourceUrl`, or from `subject` plus
  the configured base URL for each resource. The identity is `source` + `id`. Verify with unit tests for each
  resource type, both modes, missing attributes and an unknown type.
- [x] 8.2 Pair a classic notification with its CloudEvent twin: `vorm`, `wijzigingssleutel` and `tweeling_van`
  (the columns are already in the migration of 6.1), an advisory lock per key, and one-to-one
  pairing with status `TWEELING`. Verify with repository itests for each order, for two changes in one second, for
  the redelivery of a twin, and for two resources in the same second.
- [x] 8.3 Prove that echo matching accepts a creation time cut to the second: its tolerance of 5 seconds already
  covers it, so only a test is added. Verify with `NotificationEchoCorrelationTest`.

## 9. Real Open Notificaties in the itests (PZ-13570)

- [x] 9.1 Enable `opennotificaties` in the `itest` kind profile with the Open Zaak and Objecten workers. Set
  `NOTIFICATIONS_SOURCE` on Open Zaak and Objecten. In the itest stack, ZAC has two abonnementen on kanaal `zaken`,
  one classic and one with `send_cloudevents`, both filtered on bronorganisatie `100000009`, which only the chain
  itests use. Verify that `./start-kind.sh` and the itest stack come up and that the ZAC logs show both
  abonnement types arriving.
- [x] 9.2 Keep the hand-made posts of the other itests. Open Notificaties sends ZAC only the zaken of the chain
  itests, so the timing of the rest of the suite does not change. A suite that waits for real notifications
  everywhere is a possible follow-up. Verify with the full `./gradlew itest`.
- [x] 9.3 Add chain itests: a zaak change reaches ZAC as a classic notification and as a CloudEvent, one of the two is
  stored as `TWEELING`, and the change has one effect (one e-mail, one index update).

## 10. Handling failed notifications again and werkinstructie (PZ-13570)

- [x] 10.1 Add `NotificatieAdminRestService` under `/rest/admin/notificaties` (beheerder, `beheren` right):
  `GET /mislukt` paged, `POST /{id}/opnieuw-verwerken` (`404`, `409`), `POST /mislukt/opnieuw-verwerken`. The
  reset goes through the repository and wakes the worker. Verify with unit tests, and with an itest in which a
  handler fails for good, a beheerder lists it and has it handled again, and only the failed handler runs.
- [x] 10.2 Write `docs/manuals/notificaties-guide/README.md`: the log event, the admin endpoints with example calls,
  the Open Notificaties resend for notifications that never reached ZAC, the configuration, and `NOTIFICATIONS_SOURCE`
  before switching to CloudEvents. Verify that each documented call works as written against kind. The token, the
  list and the three posts ran as written against a kind stack with the ZAC image of the top layer, and answered
  `200`, `204`, `409`, `404` and `{"aantal": 0}` as documented. The resend actions were checked in the admin of Open
  Notificaties 1.17; they send to every matching abonnement, which the guide now says.

## 11. Integration check

- [x] 11.1 Run `./gradlew spotlessApply detektApply detekt build` and the full `./gradlew itest` on the top layer, and
  check that every layer builds on its own (`./gradlew build -x test` per layer). CI ran the build, the unit tests and
  the three itest shards on each layer with code, all green; the first layer holds only documents.

## Workflow follow-up

- Split the work into a GitHub stack with `gh stack init` in the order of the groups above, then `gh stack submit`.
- Move PZ-13566, PZ-13568 and PZ-13570 to "In review" when the stack is ready.
- Archive this change after the stack is merged.
