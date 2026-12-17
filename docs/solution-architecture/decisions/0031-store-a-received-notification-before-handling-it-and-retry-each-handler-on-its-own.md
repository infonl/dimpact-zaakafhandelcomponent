---
status: proposed
date: 2026-12-12
decision-makers: Team Genève
tags: [backend, notifications, reliability, database]
---

# Store a received notification before handling it, and retry each handler on its own

## Context and Problem Statement

ZAC keeps its search index, signaleringen, inbox and ontkoppelde documenten and Flowable process data in line with
Open Zaak through notifications from Open Notificaties. ZAC ran nine handlers inside the request of Open Notificaties.
Each handler logged an error and ZAC still answered `204`, so Open Notificaties never delivered that notification
again, and the data of that handler stayed out of sync without a trace. Open Notificaties delivers at least once, and
it retries a failed delivery for about 24 hours. ZAC recognised a repeated delivery only for 1 minute, in the memory of
one instance. [PZ-13568](https://dimpact.atlassian.net/browse/PZ-13568), from spike
[PZ-13294](https://dimpact.atlassian.net/browse/PZ-13294).

## Decision Drivers

* No notification is lost because of a handler error, a timeout or a restart of ZAC.
* A handler that succeeded does not run again when another handler of the same notification is retried, so that no
  e-mail is sent twice.
* A repeated delivery is recognised for as long as Open Notificaties can deliver it again.
* One instance handles a notification when ZAC runs more than one instance.
* Beheer can see which notifications failed and have them handled again.
* One change that Open Notificaties delivers both as a classic notification and as a CloudEvent is handled once.
* No new infrastructure.

## Considered Options

* Store the notification in a table of the ZAC database, answer `204`, and handle it in a worker of ZAC with a status
  and retries per handler
* Answer `500` when a handler fails, so that Open Notificaties delivers the notification again
* Handle the notification in a Flowable asynchronous job
* Put the notification on a message broker

## Decision Outcome

Chosen option: "Store the notification in a table of the ZAC database, answer `204`, and handle it in a worker of ZAC
with a status and retries per handler", because it is the only option that retries a failed handler without running
the other handlers again and needs no new infrastructure.

* The endpoint stores each notification in `ontvangen_notificatie` and answers `204`. A notification that is already
  in the table is not stored again. A handled notification stays in the table for 2 days. A notification that failed
  for good stays for a configurable period, never shorter than 2 days.
* A worker in ZAC claims stored notifications with `SELECT … FOR UPDATE SKIP LOCKED` and a lease, runs their handlers
  as the system user, and stores the result per handler in `ontvangen_notificatie_handler`. It retries only a failed
  handler, with a backoff that doubles from 30 seconds to at most 1 hour, up to a configurable number of attempts.
* The handlers work on a change event that does not depend on the transport, so that a classic notification and a
  CloudEvent are handled in the same way.

### Twins of one change

Open Notificaties turns one published notification into a classic notification for one abonnement and a CloudEvent
for another. The two deliveries share no id, so the identity of a delivery does not recognise them as one change.

* For both forms, ZAC computes a `wijzigingssleutel`: the SHA-256 hex of kanaal, resource, actie, resource UUID, main
  resource UUID and the creation time cut to the second. The time is cut because a CloudEvent carries `time` in whole
  seconds, while a classic notification carries `aanmaakdatum` in microseconds. UUIDs are used instead of URLs,
  because ZAC derives the URL of a CloudEvent from its `subject`.
* In the transaction that stores a new delivery, ZAC first takes a `pg_advisory_xact_lock` on the hash of the key, so
  that two deliveries of the same change that arrive at the same time are paired, not both handled.
* ZAC pairs a new delivery with the oldest stored delivery that has the same key, the other form, and no twin yet. The
  new delivery is stored with status `TWEELING` and `tweeling_van` pointing at that delivery, and it is not handled.
  Each delivery is paired at most once, so two changes of one zaak in one second still form two pairs, and both are
  handled.
* When the delivery found has failed for good, the new delivery schedules that delivery again instead of being
  stored as `TWEELING`, so that no change is left that is never handled.
* A CloudEvent without `time` is never paired, because the time of receipt is not the time of the change.

The considered alternative was to handle both deliveries and rely on the idempotent handlers. It needs no key, no lock
and no pairing, but it runs every handler of a change twice when ZAC has an abonnement for both forms. Because a missed
pair costs only such an idempotent second run, ZAC pairs only deliveries of different forms that carry a `time`.

This ADR complements [ADR 0008](0008-update-the-ui-without-waiting-for-notifications-on-zac-initiated-changes.md).
ZAC still sends the screen events of its own writes directly, and it still handles the notifications of those writes
for their other effects, now through the worker.

### Consequences

* Good, because a failed handler is retried by ZAC itself, independent of the configuration of Open Notificaties.
* Good, because a handler that succeeded does not run again, so a retry sends no second e-mail.
* Good, because a repeated delivery is recognised in every instance and after a restart.
* Good, because a notification that failed for good is in the database, where beheer can list it and have it handled
  again.
* Good, because a change delivered both as a classic notification and as a CloudEvent runs its handlers once.
* Bad, because the effects of a notification come up to a few seconds later than when the handlers ran in the
  request.
* Bad, because every handler must be idempotent, which ZAC now tests with a test per handler that handles the same
  change event twice.
* Bad, because one worker handles one notification at a time. A burst of notifications, such as a bulk import, delays
  the inbox, signaleringen and screen events of the notifications after it for every user. ZAC runs one replica, so no
  second instance shares the work.
* Bad, because pairing twins adds a key, an advisory lock and a status to the store. A key cut to the second can pair
  two different changes of one resource in that second; this is harmless, because both deliveries carry the same
  codes and resource and every handler reads the current state from the ZGW APIs.
* Bad, because ZAC no longer answers `500` or `503` to Open Notificaties for a problem in a handler, so the delivery log
  of Open Notificaties no longer shows such a problem. The logs of ZAC show it instead.

### Confirmation

The integration tests check that a duplicate delivery is handled once and that a handler that failed is retried. Each
handler class has a unit test that handles the same change event twice. That a new handler gets such a test is not
checked automatically. A rule such as ArchUnit could only check that a test class exists for each handler, not that a
test in it handles the same change event twice, so the review of a new handler checks it.

## Pros and Cons of the Options

### Store the notification in a table of the ZAC database and handle it in a worker of ZAC

* Good, because it needs only the PostgreSQL database that ZAC already uses.
* Good, because the status per handler allows a retry of only the failed handler.
* Good, because Open Inwoner uses the same pattern for the notifications it receives.
* Bad, because ZAC has to clean up the table.

### Answer `500` when a handler fails

* Good, because it needs no change in the data model.
* Bad, because a retry runs every handler again, also the ones that sent an e-mail.
* Bad, because Open Notificaties stops after about 24 hours and then deletes the notification without a trace.

### Handle the notification in a Flowable asynchronous job

* Good, because Flowable already has a job executor with retries.
* Bad, because it couples notification handling to the process engine, whose data is one of the things that the
  notifications keep in sync.
* Bad, because Flowable retries a job as a whole, not per handler.

### Put the notification on a message broker

* Good, because brokers offer retries and dead-letter queues.
* Bad, because it adds infrastructure to every installation of ZAC for one consumer.

## More Information

* OpenSpec change `reliable-notification-intake`.
* [Notificaties API, consumer](https://vng-realisatie.github.io/gemma-zaken/standaard/notificaties-consumer/): "Consumers
  MOETEN er tegelijkertijd ook van uit gaan dat een bericht verloren kan gaan."
* [Delivery guarantees of Open Notificaties](https://open-notificaties.readthedocs.io/en/latest/delivery_guarantees.html).
