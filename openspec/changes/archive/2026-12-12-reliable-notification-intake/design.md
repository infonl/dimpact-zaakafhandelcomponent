# Design

## Context

See proposal.md (Why). The current state that shapes the approach:

- **Endpoint.** `NotificationReceiver` (`POST /rest/notificaties`) reads the body itself. It answers `403` without a
  body, `400` without a body, and `204` for unknown codes. It runs nine handlers synchronously. Each handler catches
  `RuntimeException` and logs it, except the productaanvraag handler, which throws.
- **Duplicates.** `InMemoryReceivedNotificationStore` recognises a delivery for 1 minute, in one pod. A delivery that
  arrives while the first is still being handled gets `503`.
- **Background work.** ZAC has no EJB timers. Background loops are `@ApplicationScoped` beans with a JDK scheduled
  executor (`PoliciesDeployer`, `SearchIndexChangeNotifier`) or a coroutine (`ZtcCacheRefresher`). They run as the
  system user (`runAsSystemUser`) and log per unit of work (ADR 0030). Their threads have no JTA context, so database
  work goes through `@Transactional` repositories.
- **Locking.** Nothing uses row locks yet. `ProductaanvraagClaimRepository` uses an atomic
  `INSERT … ON CONFLICT … DO UPDATE` in `REQUIRES_NEW`.
- **Open Notificaties** (researched in its source, 1.17 in kind, 1.18 latest):
  - It counts any 2xx as success and retries 7 times over about 24 hours.
  - A classic notification has **no id**, and an admin resend posts the same body.
  - A CloudEvent is sent in structured mode only:
    - `id` is a UUID that stays the same across retries, but is new on an admin resend.
    - `type` is `nl.overheid.<kanaal>.<resource>.<actie>`.
    - `subject` is only the **UUID** of the resource, not its URL.
    - `data` is `kenmerken` plus `hoofdObject`, and `time` has seconds precision.
  - Open Notificaties rejects a publish without `source` when a CloudEvents abonnement matches. Open Zaak (≥ 1.27)
    and Objecten (≥ 4.0) send `source` only when `NOTIFICATIONS_SOURCE` is set.
- **VNG consumer OAS** (`gemma-zaken/api-specificatie/nrc/consumer-api/openapi.yaml`, `1.0.0-rc1`):
  - Every response, including `204`, declares the header `API-version`.
  - Errors are `application/problem+json`, with the schemas `Fout` and `ValidatieFout`.
- **Open Inwoner** uses the same store-then-process pattern (`NotificationRecord` with a status). It has no automatic
  retry; retries are manual.
- **Replicas.** ZAC runs one replica (`replicaCount: 1`), but the design must not depend on that.

## Goals / Non-Goals

**Goals:**
- No notification is lost because of a handler error, a timeout or a ZAC restart.
- Each handler is idempotent and is retried on its own.
- The endpoint contract follows the VNG consumer OAS. Classic notifications and CloudEvents reach the handlers as the
  same change event.
- Beheer can see notifications that failed for good and offer them again.

**Non-Goals:**
- Periodic reconciliation with Open Zaak (the "polling backup" of the standard). It is a later story of the spike.
- A UI for failed notifications. Beheer uses the logs and the admin endpoints.
- Changing which abonnementen production environments use. That is a choice for each environment, explained in the
  werkinstructie.
- Ordering guarantees per zaak beyond what is described below.

## Decisions

### 1. Store first, answer 204, handle in a worker (inbox table)

The endpoint validates the delivery, stores it and answers `204`. A worker in ZAC handles it.

Alternatives:
- **Answer 5xx on a handler failure, so Open Notificaties retries.** Every handler would run again on each retry,
  retries stop after about 24 hours without a trace, and a retry depends on the Open Notificaties configuration.
- **Flowable async jobs.** This couples notification handling to the process engine, which is one of the systems
  that a notification keeps in sync.
- **A message broker.** This is new infrastructure for one consumer.

The pattern is the one of Open Inwoner, with automatic retries per handler added. An ADR (0031) records it. It
complements ADR 0008: notifications remain the source of the other effects of ZAC's own writes. ADR 0008 stays as it
is.

### 2. Tables

Two tables, created by `V111__ontvangen_notificatie.sql`. Names follow the Dutch table names of the schema.

`ontvangen_notificatie`:
- **Identity:**
  - `id_ontvangen_notificatie` (sequence).
  - `bron` and `bericht_id`, with `UNIQUE (bron, bericht_id)`.
  - `vorm` (`KLASSIEK` or `CLOUDEVENT`), `wijzigingssleutel` (indexed) and `tweeling_van` (nullable reference to the
    row this delivery is the twin of). See decision 3.
- **The change event:** `kanaal`, `hoofd_object`, `resource`, `resource_url`, `actie`, `aanmaakdatum` and
  `kenmerken` (`jsonb`).
- **Processing state:**
  - `status`: `TE_VERWERKEN`, `VERWERKT`, `MISLUKT` or `TWEELING`. A twin is stored without handler rows, only so
    that its own redeliveries are recognised.
  - `pogingen`, `ontvangen_op`, `volgende_poging_op`, `laatste_poging_op` and `vergrendeld_tot`.
- **Indexes:** `(status, volgende_poging_op)` and `(ontvangen_op)`.

`ontvangen_notificatie_handler`:
- Primary key `(id_ontvangen_notificatie, handler)`, with `ON DELETE CASCADE` to the notification.
- Columns `status` (`TE_VERWERKEN`, `GESLAAGD`, `MISLUKT`), `pogingen`, `laatste_poging_op` and `laatste_fout` (the
  class name and message of the last failure, cut to 1000 characters).
- A row is added when a handler declares that it applies to the change event. Handlers that do not apply get no row,
  so the table only shows real work.

Alternative: one `jsonb` column with the status per handler. A separate table is easier to query for beheer and in
itests (`ItestKindStack.queryZacDatabase`).

### 3. Identity of a delivery and the 2-day window

- **CloudEvent:** `bron` = `source`, `bericht_id` = `id`, as the NL GOV profile prescribes ("source + id is unique";
  consumers may treat equal pairs as duplicates).
- **Classic notification:** it has no id. `bron` is the fixed value `urn:zac:notificaties:klassiek`. `bericht_id` is
  the SHA-256 hex of `kanaal`, `hoofdObject`, `resource`, `resourceUrl`, `actie` and `aanmaakdatum` (normalised to an
  `Instant`). An admin resend posts the same body, so it is recognised. This is a stronger key than the current
  in-memory identity, which leaves out `hoofdObject` and `resource`.
- **Storing** is one native statement in `REQUIRES_NEW`:
  `INSERT … ON CONFLICT (bron, bericht_id) DO UPDATE SET status = 'TE_VERWERKEN', pogingen = 0, volgende_poging_op =
  now() … WHERE ontvangen_notificatie.status = 'MISLUKT'`.
  - A delivery of a notification that ZAC already has is a no-op.
  - A delivery of one that failed for good schedules it again: its `MISLUKT` handler rows are reset to
    `TE_VERWERKEN`. The admin endpoint of decision 11 uses the same reset.
- **Classic and CloudEvent twins.** Open Notificaties turns one published notification into a classic notification for
  one abonnement and a CloudEvent for another. The two share no id. A classic notification carries `aanmaakdatum` in
  microseconds, while the CloudEvent carries the same moment as `time`, cut to whole seconds, and the resource only as
  the UUID in `subject`. So ZAC computes for both forms a `wijzigingssleutel`: the SHA-256 hex of kanaal, resource,
  actie, resource UUID, main resource UUID and the creation time cut to the second. UUIDs are used instead of URLs
  because the CloudEvent URL is derived (decision 7).
  - In the transaction that stores a new delivery, ZAC first takes `pg_advisory_xact_lock` on the hash of the key. So
    two deliveries of the same change that arrive at the same time are paired, not both handled.
  - It then looks for the oldest row with the same key, the **other** `vorm`, no `tweeling_van`, and no twin pointing
    at it. When it finds one, the new delivery is stored as `TWEELING` with `tweeling_van` set to that row, and it is
    not handled.
  - Each row is paired at most once. When a zaak changes twice in one second, the four deliveries form two pairs, so
    both changes are still handled. Which classic notification pairs with which CloudEvent does not matter: both
    carry the same codes and resource, and every handler reads the current state from the ZGW APIs.
  - Wrongly not pairing only costs an idempotent second run. Wrongly pairing two different changes is prevented by the
    one-to-one rule and by the resource UUID in the key.
  - When the row found has failed for good (`MISLUKT`), the new delivery is treated as a delivery of that row: its
    failed handlers are scheduled again, as above. Storing a `TWEELING` there would leave a change that is never
    handled. The same holds for a redelivery of a delivery that is already stored as `TWEELING`: when its original
    has failed for good, the original is scheduled again.
  - A CloudEvent without `time` (optional in CloudEvents 1.0) gets the time of receipt as its creation time. It
    is never paired as a twin, because the time of receipt is not the time of the change. An idempotent second run is
    cheaper than a wrong pair.
  - Two CloudEvents, or two classic notifications, are never paired by this key. Within one form, only the identity of
    a delivery counts. An admin resend of a CloudEvent gets a new `id` and is handled again, which is harmless.
- **The window.** Every handled notification is kept for 2 days, because Open Notificaties retries for up to about
  24 hours. A delivery within that window is therefore recognised (product owner decision). The in-memory store and
  its `503` answer are removed.

### 4. The worker

- **Loop.** `NotificationProcessor` is an `@ApplicationScoped` bean with a single-thread scheduled executor, as in
  `PoliciesDeployer`. It polls every 5 seconds. The endpoint also wakes it as soon as a notification is stored, so
  normal latency is well under a second, comparable to today. The startup observer of the worker has a later
  `@Priority` than the other startup observers, so the worker starts after the database migrations, the configuration
  and the start of the ZTC cache refresh. The ZTC caches fill on demand, so a handler that runs before the first
  refresh has finished reads the ZTC directly.
- **Claiming a notification** is one native statement in `REQUIRES_NEW`:
  ```sql
  UPDATE ontvangen_notificatie SET vergrendeld_tot = now() + interval '5 minutes'
  WHERE id IN (SELECT id FROM ontvangen_notificatie
               WHERE status = 'TE_VERWERKEN' AND volgende_poging_op <= now()
                 AND (vergrendeld_tot IS NULL OR vergrendeld_tot < now())
               ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED)
  RETURNING id
  ```
  The worker claims one notification at a time and claims the next one when it is done, until none is due or it has
  handled 100 in this round; it then starts the next round at once, so that the hourly retention job, which shares
  its thread, also runs while notifications keep arriving. A lease
  taken for a batch would run out for the last notifications of a slow batch while they still wait, and another
  instance could then claim them.
  The row lock lasts only for this short transaction. The lease (`vergrendeld_tot`) keeps other instances away while
  the handlers run, and expires if the instance dies.
  - The claim also writes a new token (`vergrendeld_door`). The worker renews the lease before each handler, and every
    write of the worker checks the token. A handler can outlast the lease, because one ZGW call alone may take 300
    seconds; another instance may then claim the notification and run the same handlers, which is safe because they
    are idempotent. The token keeps the first instance from overwriting the results of the second or ending its
    lease: when a write finds another token, the first instance logs that it lost the lease and leaves the
    notification. One long transaction around the handlers was rejected: the
  handlers write to the ZAC database in their own transactions, and an external call would hold a database lock
  for its whole duration.
- **Running the handlers.** For each claimed notification, as the system user and as one unit of work
  (`UnitOfWorkType.NOTIFICATION`):
  - Run every handler row that is not `GESLAAGD`, in a fixed order. A handler that already failed its maximum number
    of attempts is not run again but counts as failed, for when ZAC stopped after recording its last attempt and
    before ending the attempt of the notification. Catch every `Throwable`: a handler that throws an
    `Error`, such as a `NoClassDefFoundError`, has a failed attempt like any other failure, so that it reaches the
    maximum instead of being claimed again after every lease.
  - Record the result per handler in `REQUIRES_NEW`.
  - Then set `VERWERKT` when all handlers succeeded, `MISLUKT` when a failed handler reached the maximum number of its
    own attempts, or else `volgende_poging_op = now() + backoff`. In each case clear the lease. A handler that
    `runsAfter` postponed has not had an attempt, so it gets the full number of attempts after its prerequisites
    succeed.
- **Errors outside the handlers.**
  - A stored notification that the worker cannot map, for example because a later release removed its handler code
    or an enum constant, is set to `MISLUKT` with a `SEVERE` log event, and the worker goes on with the next one. The
    admin list shows it with what can be read, marked as unreadable, with every stored handler and its stored status,
    so that the beheerder sees why. The retention job removes it like any failed notification. Its `laatste_poging_op`
    is set only when it is empty, so the retention counts from its first failure, and an "all again" that fails it again
    at once does not extend its retention.
  - A database error while the worker reads a notification is not a reason to give up on it. It ends the run with
    the lease still set, and the notification is claimed again when the lease has expired.
  - The scheduled run catches every `Throwable`, because an error that escapes it stops the fixed-delay schedule for
    good.
- **Shutdown.** When ZAC stops, the executor interrupts the worker. The worker then claims no further notification,
  also when a handler swallowed the interrupt. A
  handler run that ends because of the interrupt is not counted as an attempt: the notification keeps its lease and is
  handled again after a restart, when the lease has expired.
- **Backoff:** `min(30 s · 2^(attempt − 1), 1 h)`, with a default maximum of 10 attempts. The 9 delays between them
  add up to 30 s · (2^7 − 1) + 2 · 1 h, about 3 hours in total. The maximum is configurable through
  `NOTIFICATION_PROCESSING_MAX_ATTEMPTS`.
- **Order.** Notifications are claimed in order of `id`. A notification that waits for a retry does not block later
  ones. The handlers read the current state from the ZGW APIs, which are information-poor, so a handler that is
  retried after a later change still works on the current state.

### 5. Handlers as separate classes on a change event

`NotificationReceiver` is split up:
- `ChangeEvent` is a data class with kanaal, main resource URL, resource, resource URL, actie, creation time and
  kenmerken.
- Interface `ChangeEventHandler` has a `name` of enum `ChangeEventHandlerName` (stored as its fixed `code` in
  `handler`), `appliesTo(event)`, `handle(event)` and `runsAfter: Set<ChangeEventHandlerName>`.
- There are nine implementations, one per current `handleXxx`. `ChangeEventHandlers` lists them explicitly in the
  order they run, so that the order is visible in one place and a reviewer sees a new handler.

`handle` throws on failure instead of logging and swallowing. A `404` for the handler's own resource, for example a
document deleted before its `create` notification is handled, is not a failure: a retry cannot help. The handler logs
a warning and returns, so it counts as succeeded. This applies only to the read of the resource that the handler works
on. A `404` for another resource that the handler reads on the way fails the attempt, because that resource may be
back, or the index would stay stale without anyone noticing. `runsAfter` expresses the zaak-delete order: Flowable
process data runs after signaleringen and indexing, because both list the taken of the zaak from Flowable. A handler
whose prerequisite has not succeeded is postponed in that attempt, which does not count as a failure.

A failed attempt needs a `handle` that throws. Two kinds of work do not throw, and this change leaves them as they
are:
- **Adding or updating an object in the search index.** `IndexingService` catches the failure, for example because
  Solr is down, and puts the object in `SearchIndexRetries`. That is a retry of its own, in memory, with up to 120
  attempts, and a complete reindex brings the index up to date after a restart. The indexing handler therefore
  succeeds, and the worker does not retry it. Only removing a deleted zaak and its taken from the index throws, so
  only that is a failed attempt that the worker retries.
- **Asynchronous work.** The signaleringen handler fires a CDI event with `fireAsync`. `SignaleringEventObserver`
  reads the rol and sends the e-mail later, and only logs a failure. The indexing handler reindexes the documenten of
  a zaak with `addOrUpdateInformatieobjectenForZaakAsync`. A failure in either is logged and is not a failed attempt,
  so a signalering can still be lost when Open Zaak is down at that moment.

Each handler has a unit test that handles the same change event twice. Where a handler only delegates, that test
proves the call, and the test of the class that owns the stored state proves that a second call leaves it the same:
- The inbox document, signalering e-mail and productaanvraag handlers have an itest as well.
- **Detached documents, Flowable process data and zaaktype.** The tests of `DetachedDocumentService`, `CmmnService`,
  `BpmnService` and `ZaaktypeConfigurationBeheerService` show that the second call finds nothing to delete, or stores
  the configuration that the first call created without a second next version.
- **Indexing.** Solr stores a document under its id, so adding the same object again replaces it, and removing a
  removed object removes nothing. The zaak delete has its own scenario.
- **Besluittype, informatieobjecttype and screen events.** These handlers store nothing: they clear a cache entry and
  tell the screens to read again. Doing that twice has the same outcome as once, so a call count is enough.

The adapters for the classic notification and the CloudEvent each produce a `ChangeEvent`. Nothing below the
adapters sees the transport.

### 6. Endpoint contract (consumer OAS)

- **Vendored spec.** The VNG consumer OAS goes in `src/main/resources/api-specs/notificaties/consumer-openapi.yaml`,
  with a header that names its source and version. A `generateNotificatiesConsumerModels` task generates `Notificatie`,
  `Fout`, `ValidatieFout` and `FieldValidationError` into `nl.info.client.notificaties.model.generated`, as the other
  specs do (models only).
- **Reading the body.** The endpoint keeps reading the body with `jakarta.json`, so that it can name each invalid
  field in `invalid-params`. It then fills the generated `Notificatie`. JSON-B binding would fail on the first error
  without naming the field.
- **Lengths.** The OAS limits `kanaal` to 50 characters, `resource` and `actie` to 100, and each `kenmerken` value to
  1 to 1000. The URL fields `hoofdObject` and `resourceUrl` have no limit in the OAS, but their columns hold 1000
  characters, so a longer URL is refused too. A value outside these limits is answered with `400` and the field in
  `invalid-params`, before it reaches the database.
- **Kenmerken** values that are a JSON number or boolean are accepted as their string form. Open Notificaties passes
  on what the producer sent, and refusing it would make Open Notificaties drop the notification.
- **aanmaakdatum** is parsed by a lenient parser. It accepts ISO 8601 date-times with an offset or `Z`, 0 to 9
  fraction digits, and extended or basic offsets. It resolves strictly, so an impossible date such as 30 February is
  refused instead of moved to the last day of the month. The REST-wide `ZonedDateTimeAdapter` is not changed. The dead
  `@JsonbDateFormat` goes away together with the old model.
- **Content types.** The resource has no `@Consumes`, so that a wrong content type reaches the method and gets a
  `415` with a `Fout` body instead of the plain RESTEasy `415`.
- **Error bodies.** The resource builds its own `application/problem+json` bodies and catches every exception, so it
  never goes through `RestExceptionMapper`, whose `{"message": …}` format stays for the rest of the API.
- **API-version.** A `@NameBinding` `ContainerResponseFilter` adds `API-version: 1.0.0` to every response of this
  resource, including the ones RESTEasy creates. `1.0.0` is the version that Open Notificaties uses for its consumer
  spec. VNG only published `1.0.0-rc1`, and the header value is the API version, not the document version.
- **Authorization.** The `Authorization` header stays compared with `OPEN_NOTIFICATIONS_API_SECRET_KEY`, because Open
  Notificaties sends `abonnement.auth` as it is. A mismatch answers `403` with a `Fout`, as the OAS allows.

### 7. CloudEvents

- **Modes.** Structured mode (`Content-Type` starting with `application/cloudevents+json`) and binary mode (a
  `ce-specversion` header) are both accepted, as the CloudEvents HTTP binding asks of a receiver. Batch mode is
  answered with `415`.
- **Mapping:**
  - `type` `nl.overheid.<kanaal>.<resource>.<actie>` → the codes.
  - `data.hoofdObject` → main resource URL.
  - `time` → creation time.
  - The other `data` fields → kenmerken. A number or a boolean is kept as its text, as for a classic notification.
    Each kenmerk value follows the classic rule: 1 to 1000 characters, else `400` with the field in `invalid-params`.
- **Resource URL:**
  1. `dataref`, when present. Open Zaak's own CloudEvents set it.
  2. Else `data.resourceUrl`, when present, for producers that add it.
  3. Else it is derived from `subject`, the resource type and the base URL of that API in the ZAC configuration
     (for example `<zrc>/statussen/<subject>`). Nested resources (`zaakeigenschap`, `zaakbesluit`) use the
     `hoofdObject` as their parent.
  A CloudEvent whose resource URL cannot be derived, for example an `objecten` event when no Objects API is
  configured, is answered with `204` and a warning in the log, as a classic notification that ZAC cannot handle.
- **Lengths.** `id`, `source`, `dataref`, `data.hoofdObject`, `data.resourceUrl` and the resource URL derived from
  `subject` are stored in columns of 1000 characters. A longer value is answered with `400` and the field in
  `invalid-params` (`subject` for a derived URL), as for a classic notification.
- **Subject.** A `subject` that cannot be a segment of a URI path, such as `a b`, is answered with `400` and `subject`
  in `invalid-params` when ZAC needs it to derive the resource URL.
- **time** is optional in CloudEvents 1.0. Without it, the creation time is the time of receipt (see decision 3).
- **Echo matching.** Open Notificaties sends `time` in seconds. Echo matching (ADR 0008) compares `aanmaakdatum`
  with the time of the write within a tolerance of 5 seconds, which already covers a time cut to the second. A test
  proves this; the code does not change.
- **Scope.** Open Zaak's native CloudEvent types (`nl.overheid.zaken.zaak-gemuteerd` and similar) are experimental and
  not on the abonnement. They get `204` and are logged as an unknown type.

### 8. Idempotent handlers (PZ-13566)

- **Inbox documents.** `InboxDocumentService.create` returns without inserting when an inbox document or an
  ontkoppeld document already exists for the UUID. The existing unique constraints stay as the last guard. A
  constraint violation from a race is caught as "already exists".
- **Signalering e-mails.** Only a change in another system causes the signaleringtypes `ZAAK_OP_NAAM` and
  `ZAAK_DOCUMENT_TOEGEVOEGD`, and each such change creates a resource with its own URL: a rol or a
  zaakinformatieobject.
  - Before mailing one of those, the observer inserts a row in a new table `signalering_mail_verzonden`
    (`V110__signalering_mail_verzonden.sql`). The key is a SHA-256 of signaleringtype, target type, target and the
    resource and detail URLs of the signalering event, and the insert uses `ON CONFLICT DO NOTHING`. It mails only
    when it inserted the row.
  - The classic notification and the CloudEvent twin of one change carry the same resource URL, so they have one key.
    A real second assignment of the same user to the same zaak creates a new rol, so it does mail.
  - Keying on the creation time cut to the second was considered. The URL of the created resource identifies the
    change without that precision limit, and `SignaleringEvent` needs no extra field.
  - When sending fails or the mail server refuses the e-mail, the row is deleted again.
  - The rows are removed after 2 days by the retention job of the worker.
  - Alternatives:
    - Reusing `signalering_verzonden` would mix in the due-date job's own semantics.
    - Mailing only when the dashboard signalering is new does not work for users who get e-mail only.
- **Self-assigned zaak (PZ-12711).** The signaleringen handler gives the user of the write of ZAC to the zaak op
  naam signalering event, so that a user who assigns a zaak to themselves is not signalled.
  - It looks the write up with `NotificationEchoCorrelation.findWrite`, which does not use it up, because the screen
    event handler then matches the same write. The signaleringen handler therefore runs before the screen event
    handler.
  - When the signaleringen handler is retried after the screen event handler used the write up, it does not know the
    user and signals the behandelaar, as for a change that ZAC did not make.
- **Zaak delete.**
  - The indexing handler lists the taken before it removes the zaak from Solr.
  - It throws when removing the zaak or its taken fails.
  - `runsAfter` keeps the Flowable handler from running before indexing has succeeded.
- **Zaakinformatieobject destroy.** The indexing handler searches Solr for all documents, page by page, with
  `informatieobject_zaakUuid` = the UUID of the main resource. It reindexes each of them, or removes it from the
  index when the document is no longer linked or no longer exists. A `404` for its zaak or types is a failure, not a
  reason to remove it. A failure for one document does not stop the others; the handler throws afterwards, so that
  the refresh is retried.
- **Failed removal of a document.** `SearchIndexRetries` retries a failed removal of a document as a refresh of it,
  because the document may be linked to a zaak again since the removal failed. The retry therefore reads the
  Documenten and Zaken APIs, and not only Solr. On the last of its 120 attempts, a document that cannot be read is
  removed anyway, so that a deleted or detached document does not stay searchable when those APIs keep failing.
- **Productaanvraag.**
  - A new `ProductaanvraagClaimRepository.release(uuid)` deletes an `IN_PROGRESS` claim.
  - When handling fails before the zaak is created, `handleProductaanvraag` releases the claim and rethrows. The
    handler is then retried.
  - Once `createZaak` has returned, the zaak exists in Open Zaak. The steps after it run in a `try` with a `finally`
    that marks the claim as done. An error is still thrown, so the attempt fails and is logged, but the retry finds
    the claim done and creates no second zaak. When ZAC stops in the middle, the claim stays `IN_PROGRESS` and is
    reclaimed after the staleness period.
  - A claim that another handling holds and that is not stale makes the handler throw, so that the worker retries it
    with backoff. Counting it as succeeded would lose a handling that a restart interrupted: the lease of 5 minutes
    ends before the claim of 10 minutes is stale. A claim that is done counts as succeeded.
  - An inbox productaanvraag is created only when none exists for the object yet, so that a retry after a failure
    while removing its documents from the inbox finishes that work instead of failing on the unique constraint.
  - A missing object is logged and counts as success. An object that is not a productaanvraag Dimpact counts as
    success too. Both release their claim, so that no `IN_PROGRESS` row stays behind for an object that a later
    delivery cannot change.
  - The `…WithoutFailing` wrapper no longer swallows errors. Every error is retried, also one that fails the same way
    each time, such as a productaanvraag that cannot be read as JSON, betrokkenen without an initiator or a zaaktype
    without statustypen. Such an error fails for good once the retries are used up, so that it stays visible instead
    of being logged once and acknowledged. It never creates a second zaak, because it happens before the zaak is
    created, or after the claim was marked done.
- **Unknown codes** keep answering `204`. Tests are added for an unknown kanaal and an unknown actie.

### 9. Nightly due-date job

- **Transactions.** `ZaakTaskDueDateEmailNotificationService` gets `@Transactional(SUPPORTS)` at class level, as the
  project rule asks. `createSignaleringVerzonden` commits per item.
  - Before, the class-level `@Transactional` (`REQUIRED`) ran the whole job in one JTA transaction, because the job
    starts from an asynchronous observer that has no transaction of its own. A failure or a transaction timeout then
    rolled back every "verzonden" record of that run, so the next run mailed those zaken and taken again.
  - Now the job has no transaction of its own. Every write commits on its own through the `REQUIRED` methods of
    `SignaleringService`: `createSignaleringVerzonden`, and also the `deleteSignaleringVerzonden` calls that reset
    the records of zaken whose einddatum gepland or uiterlijke einddatum afdoening has changed.
  - The reads of the job run without a transaction, which the `SUPPORTS` read methods of `SignaleringService` allow.
  - The response of the admin endpoint that starts the job does not change.
- **Errors.** The work per zaak and per taak runs in a `try`: a `NotFoundException` from Open Zaak is "skipped", any
  other exception is "failed". The job goes on.
  - `MailService.sendMail` does not throw when the mail server refuses the e-mail, but returns `null`.
    `SignaleringService.sendSignalering` returns whether the mail server accepted the e-mail. The job records the
    e-mail as sent only then, and counts a refused e-mail as "failed", so that the next run sends it again.
- **Logging.** The completion log event gets counts for sent, skipped and failed.

### 10. Configuration

| Env var | Helm value | Default |
|---|---|---|
| `NOTIFICATION_PROCESSING_MAX_ATTEMPTS` | `notifications.processing.maxAttempts` | `10` |
| `NOTIFICATION_FAILED_RETENTION_DAYS` | `notifications.processing.failedRetentionDays` | `14`, never less than 2 |

Both go in `.env.example`, `charts/zac/values.yaml`, `templates/config.yaml`, a helm unittest and the chart README.

The retention of a failed notification counts from its last attempt (`laatste_poging_op`), not from its receipt, so a
notification that a beheerder had handled again and that failed again stays for the whole period. A notification that
cannot be read is the exception: its retention counts from its first failure (see decision 4).

### 11. Handling failed notifications again

`NotificatieAdminRestService` sits under `/rest/admin/notificaties`. The servlet filter already lets only beheerders
call `/rest/admin/`, and the service also checks the `beheren` right of the overige rechten, like the other admin
services. It offers:
- `GET /mislukt?page&rows`: a paged list (ADR 0019) of notifications with status `MISLUKT`, newest first. Each entry
  has the change, the failed handlers with their attempts, and `laatstePoging`. A notification that cannot be read
  is listed with what can be read and marked as unreadable, so one such row does not break the list.
- `POST /{id}/opnieuw-verwerken`: resets one `MISLUKT` notification. It answers `404` when the notification does not
  exist, and `409` when it is not `MISLUKT` or cannot be read, because a notification that cannot be read would fail
  again at once.
- `POST /mislukt/opnieuw-verwerken`: resets all of them in one statement and answers with the count. A notification
  that cannot be read is reset too, and the worker marks it as failed for good again at once. Its retention still
  counts from its first failure, so it is removed in time.

A reset sets the status of the notification and of its `MISLUKT` handler rows to `TE_VERWERKEN`, sets `pogingen` to 0
and `volgende_poging_op` to now, and wakes the worker. From there the notification follows the normal path. Handlers
that already succeeded do not run again.

There is no script and no re-posting. Re-posting would go through the duplicate check, and it needs the notification
secret on a beheer machine. Notifications that never reached ZAC are offered again with the resend action in the
admin of Open Notificaties. The duplicate check makes that safe.

The werkinstructie `docs/manuals/notificaties-guide/README.md` explains:
- the `SEVERE` log event;
- the two admin endpoints, with an example call;
- when to use the Open Notificaties resend instead;
- the configuration;
- `NOTIFICATIONS_SOURCE` before switching to CloudEvents.

A UI page on top of these endpoints is a possible follow-up story.

### 12. Integration tests with a real Open Notificaties

- **Itest profile.** The `itest` kind profile enables `opennotificaties`, with the Open Zaak and Objecten workers.
  `NOTIFICATIONS_SOURCE` is set on Open Zaak and Objecten. Open Notificaties refuses a notification without a source
  as soon as one abonnement wants CloudEvents.
- **Abonnementen.** The itest stack has two ZAC abonnementen on kanaal `zaken`, one classic and one with
  `send_cloudevents: true`. Both are filtered on bronorganisatie `100000009`, which only the chain itests use. The
  development stack keeps the classic abonnement on all 7 kanalen.
- **Helpers.** The other itests keep posting their notifications themselves. If ZAC received every change of the
  suite, the timing of each itest that writes to Open Zaak would change. That is a possible follow-up, not part of
  this change.
- **New itests:**
  - the chain;
  - a handler failure that is retried (Solr stopped, then started);
  - a duplicate delivery;
  - the endpoint contract: `API-version`, problem+json, `415`, CloudEvents in binary mode.

## Risks / Trade-offs

- **Up to about 5 seconds of extra latency** before screen events and the index follow a change made outside ZAC, if
  the wake-up is missed. → The endpoint wakes the worker. ZAC's own writes already send their screen events directly
  (ADR 0008).
- **The inbox table grows when ZAC is down for a long time or a handler keeps failing.** → Failed notifications are
  bounded by the retention period. Handled ones stay 2 days, at a few thousand rows a day per municipality. The
  retention job removes the expired rows with one `DELETE` statement, which is enough at these volumes.
- **One worker handles one notification at a time.** A burst, such as a bulk import or a published catalogus, delays
  the inbox, signaleringen and screen events of later notifications for everyone. → Accepted: ZAC runs one replica,
  and a delay is better than a lost or doubled effect. Parallel handling is left out until a burst proves to be a
  problem.
- **One slow call stops the queue.** A handler waits up to the read timeout of the ZGW client, 300 seconds, for one
  call to Open Zaak. With one worker and one replica, no other notification is handled meanwhile, so screen events,
  signaleringen, indexing and new inbox documents wait for everyone. Such a call can also outlast the lease of 5
  minutes, because the lease is renewed only before each handler; another instance cannot take the notification
  over, because ZAC runs one replica. → Accepted: the read timeout is reached only when Open Zaak hangs, and then the
  other handlers would mostly fail on it too. A shorter read timeout for the worker, or parallel handling, is left
  until it proves to be a problem.
- **A retried signaleringen handler can lose who made the change.** The screen events handler uses up the recorded
  ZAC write (`matchNotification`), and the signaleringen handler only looks it up (`findWrite`), so signaleringen
  runs first. When signaleringen fails and screen events succeeds in the same attempt, the retry of signaleringen
  finds no write and no actor, so a self-signalering, such as "zaak op naam" for a user who assigned the zaak to
  themselves, is not suppressed. The same happens when another instance retries it, because the recorded writes are
  kept in memory per instance. → Accepted: it needs the synchronous part of the signaleringen handler to fail, which
  is rare, and before this change such a signalering was lost entirely. Making screen events wait for signaleringen
  through `runsAfter` would delay the live updates of every user whenever signaleringen fails.
- **A failing handler may block a zaak-delete handler through `runsAfter` for hours.** → The worker logs this with
  the handler. The notification ends as `MISLUKT` and a beheerder can have it handled again.
- **CloudEvent resource URLs are derived from the ZAC configuration** and may differ from what Open Zaak uses
  externally. → Prefer `dataref` and `data.resourceUrl`. Most handlers use only the UUID. The derivation is
  unit-tested for every resource.
- **Itests with a real Open Notificaties are slower and depend on its delivery timing.** → Kind sets the delivery
  interval of Open Notificaties low. Tests wait on the observable effect, not on a fixed sleep. The itest shards are
  rebalanced if needed.
- **The worker retries only what a handler throws.** A failed add or update in the search index is retried in
  memory by `SearchIndexRetries`, and a failure in the asynchronous signaleringen and documenten work is only logged
  (decision 5). → Accepted for this change. Calling that work synchronously, so that a failure counts as a failed
  attempt, needs its own guard against a second e-mail on a retry and is left for a later story.
- **Behaviour change for Open Notificaties:** ZAC no longer answers `503` or `500` for a handler problem. This is
  intended: the retry is now ZAC's.

## Migration Plan

1. Deploy. Flyway creates the tables, and the worker starts. No data migration is needed. Notifications that are in
   flight during the deploy are retried by Open Notificaties as before.
2. Optional, per environment: set `NOTIFICATIONS_SOURCE` on Open Zaak and Objecten, then switch the ZAC abonnement to
   `send_cloudevents`. The werkinstructie describes this.
3. Rollback: the previous ZAC version ignores the new tables. Notifications that were stored but not yet handled are
   lost on a rollback. Beheer can list them before rolling back and have Open Notificaties resend them afterwards.

## Open Questions

- Which `bron` URN the itest kind stack sets for Open Zaak and Objecten. A fixed value such as
  `urn:nld:oin:00000000000000000000:systeem:openzaak-kind` is enough. The real OIN is a choice for each environment.
