## Why

Spike [PZ-13294](https://dimpact.atlassian.net/browse/PZ-13294) found that a notification that ZAC fails to handle is
lost for good. ZAC runs nine handlers inside the request of Open Notificaties, logs a failure and still answers `204`,
so Open Notificaties never delivers it again. The duplicate guard lives in the memory of one pod for one minute, while
Open Notificaties retries a delivery for about 24 hours. Several handlers break on a second delivery: a second
`document created` gives HTTP 500, a signalering e-mail is sent twice, and a failed productaanvraag keeps its claim
for 10 minutes. The search index, signaleringen and Flowable data then drift away from Open Zaak without a trace.

The endpoint also deviates from the consumer OAS of the Notificaties API (no `API-version` header, no
`application/problem+json` errors) and cannot receive NL GOV CloudEvents, which are on the "pas toe of leg uit" list,
which Open Notificaties can send per abonnement, and which VNG takes into ZGW Next.

This change covers three stories that build on each other:
[PZ-13566](https://dimpact.atlassian.net/browse/PZ-13566) (idempotent handlers),
[PZ-13568](https://dimpact.atlassian.net/browse/PZ-13568) (store first, then process, with retries) and
[PZ-13570](https://dimpact.atlassian.net/browse/PZ-13570) (VNG consumer OAS, CloudEvents and handling missed notifications again).

## What Changes

- **Idempotent handlers (PZ-13566).**
  - A second `document created` notification no longer gives HTTP 500.
  - A late upload notification does not put a document that was detached in the inbox.
  - A signalering e-mail is sent once per event.
  - A zaak delete removes the Solr data before the Flowable data, and a Solr failure stops it before Flowable.
  - A detached document (zaakinformatieobject `destroy`) is updated in the search index.
  - A productaanvraag that fails before its zaak exists releases its claim at once. Once its zaak exists, a failure
    marks the claim as done, so that a retry creates no second zaak.
  - `aanmaakdatum` is accepted in every ISO 8601 date-time format.
- **Robust nightly due-date job (PZ-13566).** The job sends signaleringen, not notifications, but it breaks on what
  a lost notification leaves behind: a zaak that was deleted in Open Zaak and is still in the search index. The job
  for e-mails about the due dates of zaken and taken therefore skips a zaak that no longer exists, goes on with the
  next one, and keeps the records of the e-mails it already sent.
- **Inbox table (PZ-13568).**
  - The endpoint stores each notification in the ZAC database and answers `204` at once.
  - A worker handles stored notifications and keeps a status for each handler. Only a handler that failed is retried,
    with backoff and a maximum number of attempts.
  - In a cluster, one ZAC instance handles a notification.
  - A notification that fails for good is logged for beheer. Its retention is configurable through an env var and a
    Helm value.
  - A notification that ZAC handled is kept for 2 days, so that a delivery of it within that time is recognised and
    not handled again. **BREAKING (behaviour):** the endpoint no longer answers `503` for a notification that is
    still being handled, and no longer `500` when a handler fails.
- **Transport-independent change event.** The handlers work on an internal change event, not on the notification
  payload. Both transports produce the same change event.
- **VNG consumer OAS and CloudEvents (PZ-13570).**
  - The consumer OAS of the Notificaties API is in the repository, and ZAC generates its notification model from it.
  - Every response carries an `API-version` header. Error responses are `application/problem+json` (`Fout`,
    `ValidatieFout`), also for a body that cannot be read.
  - The endpoint also accepts NL GOV CloudEvents in structured and binary mode. Duplicates are recognised by `source`
    plus `id`. A classic notification and its CloudEvent twin of the same change are handled once.
  - The integration tests run against a real Open Notificaties in the kind stack.
- **Handling again.** A beheerder can list the notifications that failed for good and have them handled again through
  the normal worker, through admin endpoints under `/rest/admin/notificaties`. A werkinstructie explains this, and
  explains the Open Notificaties admin resend for notifications that never reached ZAC.
- **ADR.** A new ADR records the inbox table and how it relates to ADR 0008.

## Capabilities

### New Capabilities
- `notification-intake`: how ZAC receives a notification. This covers the endpoint contract of the VNG consumer OAS,
  both classic notifications and CloudEvents, authentication, error responses, recognising duplicates, and storing
  before answering.
- `notification-processing`: how ZAC handles a stored notification. This covers the worker, the status per handler,
  retries with backoff, one instance per notification, retention, the logging of failures, handling failed notifications again, and what each
  handler must do so that it can handle the same change event twice.
- `due-date-email-job`: the nightly job that e-mails about the due dates of zaken and taken, and how it deals with
  zaken that no longer exist.

### Modified Capabilities
- `productaanvraag-notification-idempotency`: a claim is released when handling fails before the zaak exists, and
  marked as done when it fails after. A claim that another handling holds makes the handler retry instead of skip. A
  delivery that ZAC recognises as a duplicate no longer runs the other handlers again.

## Impact

- **Backend:**
  - `nl.info.zac.notification` gets a new receiver, adapters, a change event, a handler per concern, the inbox
    repository and the worker.
  - Also affected: `InboxDocumentService`, `SignaleringService` and its observer, `IndexingService`,
    `ProductaanvraagService` and the claim repository, and `ZaakTaskDueDateEmailNotificationService`.
- **Database:** a Flyway migration for the inbox tables.
- **API:**
  - `POST /rest/notificaties` answers `204` after storing, always sends `API-version`, and returns
    `application/problem+json` on errors.
  - It also accepts `application/cloudevents+json` and binary-mode CloudEvents.
  - New beheerder endpoints `GET /rest/admin/notificaties/mislukt` and `POST …/opnieuw-verwerken`.
- **Configuration:** new env vars with Helm values for the retention of failed notifications and the maximum number
  of attempts.
- **Operations:** before an abonnement switches to CloudEvents, Open Zaak and Objecten must have
  `NOTIFICATIONS_SOURCE` set. Without it, Open Notificaties rejects every notification on that kanaal, also for
  classic subscribers.
- **Build:** a vendored consumer OAS in `src/main/resources/api-specs/notificaties/` and a generate task for it.
- **Kind and itests:** Open Notificaties runs in the itest profile with a classic and a CloudEvents abonnement for
  ZAC, and Open Zaak and Objecten send a `source`. The other itests keep posting their own notifications; only
  `NotificationChainTest` uses the notifications of the real Open Notificaties.
- **Docs:** a werkinstructie in `docs/manuals/notificaties-guide/`, a new ADR, and `scripts/test-data` if a payload
  changes.
