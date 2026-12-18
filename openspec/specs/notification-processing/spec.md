# notification-processing Specification

## Purpose

Defines how ZAC handles a notification that it has stored. It covers running each handler, retrying only the
handlers that failed, processing in a cluster, retention, reporting to beheer and handling failed notifications again.
It also defines what each handler must do so that a change event can be handled more than once without harm.

## Requirements

### Requirement: A worker handles stored notifications in order of receipt
ZAC SHALL handle stored notifications in the background, in the order in which it received them. It SHALL start
handling a newly stored notification within 5 seconds when no earlier notification waits.

#### Scenario: Handling right after receipt
- **WHEN** ZAC stores a notification and no other notification waits
- **THEN** ZAC runs the handlers of that notification within 5 seconds

#### Scenario: ZAC restarts with stored notifications
- **WHEN** ZAC stops while notifications are stored but not yet handled, and starts again
- **THEN** ZAC handles those notifications after it starts

#### Scenario: A stored notification cannot be read
- **WHEN** the worker cannot map a stored notification, for example because its row holds a handler code or a value
  that this version of ZAC does not know
- **THEN** ZAC marks that notification as failed for good, logs a `SEVERE` event for it, and goes on with the other
  stored notifications

#### Scenario: The database fails while the worker reads a notification
- **WHEN** the database gives an error while the worker reads a stored notification
- **THEN** ZAC does not mark the notification as failed, and the worker claims it again when its lease has expired

### Requirement: ZAC keeps a status per handler
ZAC SHALL record for each stored notification, per handler, whether that handler succeeded, failed or still has to
run, with its number of attempts and the time of the last attempt.

#### Scenario: One handler fails
- **WHEN** the indexing handler fails for a notification and the other handlers succeed
- **THEN** ZAC records the indexing handler as failed with 1 attempt and the other handlers as succeeded

### Requirement: Only a failed handler is retried, with backoff and a maximum
ZAC SHALL retry only the handlers that failed for a notification. The delay SHALL double after each attempt, starting
at 30 seconds and capped at 1 hour. A handler SHALL fail for good after the configured maximum number of attempts.
A handler that throws an `Error` SHALL count as a failed attempt, as for an exception.

#### Scenario: A handler fails and then succeeds
- **WHEN** the indexing handler fails to remove a deleted zaak from the search index because Solr is down, and Solr
  is up again 2 minutes later
- **THEN** ZAC runs only the indexing handler again, after 30 seconds, 1 minute and 2 minutes, until it succeeds
- **AND** the signaleringen handler, which succeeded the first time, does not run again, so it does not fire its
  signalering events a second time

#### Scenario: A handler keeps failing
- **WHEN** a handler fails as many times as the maximum number of attempts allows
- **THEN** ZAC marks the notification as failed for good and does not retry it on its own

#### Scenario: A handler throws an Error
- **WHEN** a handler throws an `Error`, such as a `NoClassDefFoundError`
- **THEN** ZAC records a failed attempt for that handler, with the class name of the error
- **AND** the notification fails for good when that handler reaches the maximum number of attempts

#### Scenario: Maximum number of attempts is configurable
- **WHEN** beheer sets `NOTIFICATION_PROCESSING_MAX_ATTEMPTS` (Helm value
  `notifications.processing.maxAttempts`) to 5
- **THEN** a handler fails for good after 5 attempts instead of the default 10

### Requirement: A handler skips its own resource when it no longer exists
A handler that finds that its own resource no longer exists (`404`) SHALL count as succeeded and SHALL log a warning,
because a retry cannot help. This SHALL apply only to the resource that the handler works on: a `404` for another
resource that the handler reads SHALL count as a failed attempt.

#### Scenario: Resource deleted before handling
- **WHEN** a document is deleted in Open Zaak before ZAC handles its `create` notification, so the inbox document
  handler gets a `404` for it
- **THEN** the handler skips the document and counts as succeeded, ZAC logs a warning, and the handler is not retried

#### Scenario: Another resource is missing
- **WHEN** the indexing handler reindexes a zaak that exists, and a resource that it reads for that zaak gives a `404`
- **THEN** the attempt of the indexing handler fails and is retried

### Requirement: The indexing handler fails when the search index is not updated
The indexing handler SHALL fail when it cannot read a zaak, taak or document from Open Zaak or Flowable, or cannot
write it to Solr, so that ZAC retries it as any failed handler. Its retry SHALL be the only retry of that change: ZAC
SHALL NOT also queue it in the background retries of the search index. The documenten of a zaak that the handler
reindexes after a change of its authorisation are an exception: they are reindexed in the background, because that
can take longer than the lease of the notification, and a failure there does not fail the handler.

#### Scenario: Solr is down when a zaak changes
- **WHEN** ZAC handles a `zaken` notification of a status of a zaak that exists, while Solr is down
- **THEN** the indexing handler fails and is retried with backoff, until Solr is up again and the zaak is indexed

#### Scenario: Open Zaak does not answer when a document changes
- **WHEN** ZAC handles a `documenten` notification of a document update, while the Documenten API does not answer
- **THEN** the indexing handler fails and is retried

#### Scenario: One taak of a zaak cannot be indexed
- **WHEN** the indexing handler reindexes a zaak with two taken, and the first taak cannot be indexed
- **THEN** ZAC indexes the zaak and the second taak, and the attempt of the indexing handler fails and is retried

### Requirement: A failed handler does not stop the other handlers
ZAC SHALL run every handler of a notification once per attempt, also when an earlier handler fails. It SHALL run the
handlers of a zaak delete in this order: signaleringen, search index, Flowable process data.

#### Scenario: Search index fails on a zaak delete
- **WHEN** ZAC handles a zaak `destroy` and removing the zaak and its taken from Solr fails
- **THEN** ZAC does not delete the Flowable process data of the zaak in that attempt, so the taken can still be found
  and removed from Solr when the handler is retried
- **AND** ZAC deletes the Flowable process data in the first attempt after the search index handler has succeeded

### Requirement: One ZAC instance handles a notification
When more than one ZAC instance runs, a stored notification SHALL be handled by one instance at a time. An instance
that stops while handling a notification SHALL NOT block it: another instance SHALL take it over after the lease of
5 minutes ends.

#### Scenario: Two instances poll at the same time
- **WHEN** two ZAC instances look for notifications to handle at the same moment
- **THEN** each notification is handled by exactly one of them

#### Scenario: An instance stops during handling
- **WHEN** a ZAC instance stops while it handles a notification
- **THEN** another instance handles the handlers of that notification that had not succeeded, after the lease ends

#### Scenario: ZAC stops while notifications are due
- **WHEN** ZAC stops while its worker handles a notification and more notifications are due
- **THEN** the worker claims no further notification
- **AND** a handler run that ends because ZAC stops does not count as an attempt of that handler

### Requirement: Beheer sees notifications that failed for good in the logs
ZAC SHALL log a `SEVERE` event when a notification fails for good. The event SHALL name the notification, the failed
handlers and the number of attempts, and SHALL contain no personal data. Each failed attempt SHALL be logged as a
warning with the handler.

#### Scenario: Notification fails for good
- **WHEN** the indexing handler of a notification fails for the last time
- **THEN** ZAC logs a `SEVERE` event with kanaal, resource, actie, resourceUrl, the failed handler `indexing` and the
  number of attempts

### Requirement: Stored notifications are removed after their retention period
ZAC SHALL remove a handled notification 2 days after it received it. It SHALL remove a notification that failed for
good when the configured retention period has passed since its last attempt. That period SHALL be at least 2 days.

#### Scenario: Handled notification
- **WHEN** a notification was handled and was received more than 2 days ago
- **THEN** ZAC removes it

#### Scenario: Failed notification within its retention
- **WHEN** a notification failed for good 5 days ago and the retention of failed notifications is 14 days
- **THEN** ZAC keeps it, so that beheer can still offer it again

#### Scenario: Unreadable failed notification
- **WHEN** a notification that ZAC cannot map failed for good longer ago than the retention of failed notifications
- **THEN** ZAC removes it

#### Scenario: Unreadable failed notification that was handled again
- **WHEN** a beheerder has all failed notifications handled again, and a notification that ZAC cannot map fails for
  good again at once
- **THEN** its retention still counts from its first failure, so that ZAC removes it in time

#### Scenario: Retention is configurable
- **WHEN** beheer sets `NOTIFICATION_FAILED_RETENTION_DAYS` (Helm value `notifications.processing.failedRetentionDays`)
  to 30
- **THEN** ZAC removes a notification that failed for good 30 days after its last attempt

#### Scenario: Retention below the duplicate window
- **WHEN** beheer sets the retention of failed notifications to 1 day
- **THEN** ZAC keeps notifications that failed for good for 2 days

### Requirement: A beheerder can list notifications that failed for good
ZAC SHALL list the stored notifications that failed for good, newest first and paged, on
`GET /rest/admin/notificaties/mislukt`. Only a user with the beheerder role SHALL be allowed to call it. Each entry
SHALL show the change, the failed handlers, the number of attempts and the time of the last attempt.

#### Scenario: Listing failed notifications
- **WHEN** a beheerder calls `GET /rest/admin/notificaties/mislukt?page=0&rows=25`
- **THEN** ZAC returns at most 25 notifications that failed for good and the total number of them

#### Scenario: A failed notification cannot be read
- **WHEN** the list holds a notification that ZAC cannot map, and a beheerder lists the failed notifications
- **THEN** ZAC lists that notification with what it can read, marked as unreadable, with every stored handler and its
  stored status, and lists the others as usual

#### Scenario: User without the beheerder role
- **WHEN** a user without the beheerder role calls an endpoint under `/rest/admin/notificaties`
- **THEN** ZAC answers `403` and changes nothing

### Requirement: A beheerder can have failed notifications handled again
A beheerder SHALL be able to have one notification, or all notifications, that failed for good handled again. ZAC
SHALL then run their failed handlers again through the normal worker, with a fresh number of attempts, without the
notification being posted again. The werkinstructie SHALL explain this.

#### Scenario: One notification
- **WHEN** a beheerder calls `POST /rest/admin/notificaties/{id}/opnieuw-verwerken` for a notification that failed
  for good
- **THEN** ZAC answers `204` and the worker runs the handlers of that notification that failed, and not the ones that
  succeeded

#### Scenario: All failed notifications
- **WHEN** a beheerder calls `POST /rest/admin/notificaties/mislukt/opnieuw-verwerken`
- **THEN** ZAC schedules every notification that failed for good again and answers with the number it scheduled

#### Scenario: Notification that did not fail
- **WHEN** a beheerder asks to handle a notification again that is waiting or was handled
- **THEN** ZAC answers `409` and changes nothing

#### Scenario: Notification that no longer exists
- **WHEN** a beheerder asks to handle a notification again that was removed after its retention period
- **THEN** ZAC answers `404`

#### Scenario: Notification that cannot be read
- **WHEN** a beheerder asks to handle a notification again that failed for good and that ZAC cannot map
- **THEN** ZAC answers `409` and changes nothing, because handling it again would fail at once

#### Scenario: All failed notifications, one of them cannot be read
- **WHEN** a beheerder calls `POST /rest/admin/notificaties/mislukt/opnieuw-verwerken` and a notification that failed
  for good cannot be mapped
- **THEN** ZAC schedules that notification too, and the worker marks it as failed for good again at once

### Requirement: Handlers work on a change event, independent of the transport
ZAC SHALL turn every classic notification and every CloudEvent into one internal change event. The change event has
kanaal, main resource URL, resource, resource URL, actie, creation time and kenmerken. Every handler SHALL work on that
change event only.

#### Scenario: Same handling for both transports
- **WHEN** ZAC receives the same zaak update as a classic notification and as a CloudEvent
- **THEN** each handler gets an equal change event and does the same work for both

### Requirement: Handling the same change event twice is harmless
Every handler SHALL leave ZAC in the same state, and SHALL send no extra e-mail, when it handles a change event that it
already handled. Each handler SHALL have a test that handles the same change event twice.

#### Scenario: Document created twice
- **WHEN** ZAC handles `documenten` / `enkelvoudiginformatieobject` / `create` twice for a document that is not
  linked to a zaak
- **THEN** there is one inbox document for it and neither attempt fails

#### Scenario: Late upload notification of a document that was detached
- **WHEN** a document was detached from its zaak and ZAC then handles the `create` notification of that document
- **THEN** ZAC does not create an inbox document for it, because it is an ontkoppeld document

#### Scenario: Signalering e-mail for the same event
- **WHEN** ZAC handles a `rol` `create` of a behandelaar twice, for a user who gets signaleringen by e-mail
- **THEN** ZAC sends that user one e-mail

#### Scenario: Signalering e-mail for a new assignment
- **WHEN** a user who gets signaleringen by e-mail becomes behandelaar of a zaak, stops being it, and becomes it again
- **THEN** ZAC sends that user an e-mail for each time, because each assignment creates its own rol

#### Scenario: Zaak deleted twice
- **WHEN** ZAC handles a zaak `destroy` twice
- **THEN** the second time finds nothing to remove and succeeds

#### Scenario: Other handlers
- **WHEN** ZAC handles the same change event twice for the indexing, inbox document, detached document, Flowable
  process data, zaaktype, besluittype and informatieobjecttype, productaanvraag and screen event handlers
- **THEN** each handler succeeds both times and the stored data is the same as after the first time

### Requirement: The search index follows a detached document
When ZAC handles a zaakinformatieobject `destroy`, it SHALL update in the search index each document that the index
still links to that zaak. A document that is no longer linked to any zaak SHALL be removed from the index.

#### Scenario: Document detached in Open Zaak
- **WHEN** a document is detached from zaak Z directly in Open Zaak and ZAC handles the zaakinformatieobject
  `destroy`
- **THEN** a search for documenten of zaak Z no longer finds that document

#### Scenario: Document still linked to another zaak
- **WHEN** a document linked to zaken Z1 and Z2 is detached from Z1
- **THEN** the search index shows the document with zaak Z2 only
