---
status: proposed
date: 2026-12-03
decision-makers: Team Genève
tags: [logging, observability, backend]
supersedes: 0021
---

# Log one record per unit of work with the fields of its log events

## Context and Problem Statement

[ADR-0021](0021-log-only-typed-log-events-through-zaclogger.md) lets ZAC log only typed `LogEvent`s, each as its own
record. To see what happened in one REST request, a reader has to find all records with the same `requestId` and
combine them. Questions such as "which requests to a zaak failed, and how long did they take?" cannot be answered with
one query. How does ZAC log one record per unit of work, a "wide event", instead of a record per log event
([PZ-13690](https://dimpact.atlassian.net/browse/PZ-13690))?

## Decision Drivers

* One record per unit of work, written when it ends, with its outcome, duration and context.
* No duplicate records: a log event of a unit of work is in the record of the unit of work only.
* No free text and no string keys in the code that logs: the typed log events stay the only way to add fields.
* The fields of every event keep their own names and values, also when two events, or two occurrences of one event,
  have a field with the same name.
* An environment that logs at `INFO` must not show the fields of events that it does not log.
* Personal data is masked as in every other record.

## Considered Options

* A unit of work in `ZacLogger` that collects the log events, written without the MDC by a JSON formatter of ZAC as one
  object per event
* The same unit of work, with the fields of the events as flat MDC keys such as `MailSendCompleted.recipient`
* The same unit of work, with the fields of every event as one JSON text in a single MDC field
* An API to add fields with a string key to the record of the unit of work
* OpenTelemetry spans only

## Decision Outcome

Chosen option: "A unit of work in `ZacLogger` that collects the log events, written without the MDC by a JSON formatter
of ZAC as one object per event", because it gives one record per unit of work in the shape that [Logging
sucks](https://loggingsucks.com/) describes, keeps every field of every event, and needs no change to the log events.

All backend logging still goes through `ZacLogger` as typed `LogEvent`s, as
[ADR-0021](0021-log-only-typed-log-events-through-zaclogger.md) decided: a fixed description, typed fields, `@Redacted`
for personal data that must stay visible as a field, and employees as their Keycloak user ID. This ADR supersedes
ADR-0021 because the fields are no longer MDC entries, and because the log events of a unit of work no longer write a
record of their own.

`ZacLogger.withUnitOfWork(unitOfWorkType) { … }` runs a unit of work. Code whose start and end are separate calls uses
`ZacLogger.startUnitOfWork` and `ZacLogger.completeUnitOfWork`. When the unit of work ends, also when it fails, it
writes one `UnitOfWorkCompleted` record:

* A log event that is logged during the unit of work, at a level that is enabled for the logger of that event, writes
  no record of its own. Its fields are added to the record of the unit of work as an object named after the event,
  `"MailSendCompleted": {"recipient": "*****"}`, or as a list of objects when the event is logged more than once. The
  field `events` lists the names of the events in the order in which they were logged.
* ZAC does not use the MDC. `ZacLogger` writes a `ZacLogRecord`, which holds the fields with their types, and
  `ZacJsonFormatter`, the JSON formatter of WildFly with that addition, writes them at the top of the JSON line, as
  JSON numbers, booleans, `null`, arrays and objects. Both classes are in the `nl.info.zac.logfilter` module, next to
  the filter that masks personal data
  ([ADR-0022](0022-mask-personal-data-in-log-records-and-their-fields-with-a-wildfly-logging-filter.md)), which also
  masks the fields of a `ZacLogRecord`. The ZAC deployment imports only that package of the module.
* The record has the type of the unit of work, its `outcome` and `durationMs`, and per type its context: for a REST
  request the HTTP method, the path template, such as `/rest/zaken/zaak/{uuid}`, and the HTTP status; for a Flowable
  job its job handler type; for a CDI event its event type. A field without a value is written as `null`, so a reader
  sees that it is empty.
* The record is written at the highest level of its events, and at least at `SEVERE` when the unit of work throws or
  answers with a server error. A client error (4xx) has `outcome=FAILURE`. Its exception is the one that the unit of
  work throws, or else the exception of the event at the highest level; the exception of any other event is only in
  the `errorType` of that event.
* A coroutine unit of work that succeeds without events writes no record, so that a background round that has nothing
  to do, such as retrying failed indexing every 30 seconds, does not fill the log
  ([PZ-13810](https://dimpact.atlassian.net/browse/PZ-13810)). Every other unit of work writes its record, also without
  events, so that every REST request stays visible with its duration.

The units of work are: a REST request under `/rest/`, a websocket message, a Flowable job, an asynchronous CDI event of
the screen events and the signaleringen, and the short coroutines that retry failed indexing, index the documents of a
zaak and refresh the ZTC caches. A coroutine that runs on another thread for a unit of work, such as calls that run in
parallel during a REST request, gets the unit of work with `ZacLogger.currentUnitOfWorkContext()`.

A log event outside a unit of work writes a record of its own, as before. This holds for the start of ZAC, logging in,
opening and closing a websocket, and long-running work, such as reindexing, whose progress must be visible while it
runs and which a crash must not lose.

### Consequences

* Good, because one record answers questions about a whole unit of work, also when tracing is disabled.
* Good, because a field keeps its own name within its event, so two events with a field of the same name lose nothing.
* Good, because the fields are at the top of the record with their JSON types, so Grafana filters `durationMs` as a
  number and finds the field of an event as `<event>_<field>`.
* Good, because a field that an event marks as `@Redacted` is `*****` in the record of the unit of work too, and the
  WildFly filter masks BSNs and IBANs in its fields before the formatter writes them.
* Bad, because searches and alerts on the `event` of a log event that now belongs to a unit of work must search the
  `events` of `UnitOfWorkCompleted` instead.
* Bad, because the events of a unit of work are only written when it ends; a unit of work that never ends, such as one
  of a ZAC that crashes, writes nothing.
* Bad, because ZAC has a JSON formatter of its own, which must keep working with the version of `jboss-logmanager` in
  WildFly.
* Bad, because searches and alerts on `mdc_<field>` must search `<field>` instead.
* Bad, because `requestId` and `employee` are no longer in the MDC, so records of WildFly and libraries no longer have
  them.

### Confirmation

The unit tests of `ZacLogger` confirm which events a unit of work collects and at which level and with which exception
it is written. The unit tests of `ZacJsonFormatter` confirm the nested objects and lists, also after masking. The
integration test `LoggingTest` confirms that the console handler uses `ZacJsonFormatter` and that a REST request writes
one record.

## Pros and Cons of the Options

### A unit of work in `ZacLogger` that collects the log events, written without the MDC by a JSON formatter of ZAC as one object per event

* Good, because the record has the shape of a wide event, with an object per event.
* Good, because the code that logs does not change.
* Bad, because ZAC maintains a JSON formatter, although it only changes how the MDC is written.

### The same unit of work, with the fields of the events as flat MDC keys such as `MailSendCompleted.recipient`

* Good, because it is the naming convention of OpenTelemetry attributes, and works with the JSON formatter of WildFly.
* Bad, because the raw JSON is harder to read than an object per event.
* Bad, because MDC values are texts, so `durationMs` is the text `"412"`, and the fields stay under `mdc`.

### The same unit of work, with the fields of every event as one JSON text in a single MDC field

* Good, because it needs no formatter of our own.
* Bad, because the JSON text is escaped in the record, so Grafana cannot search its fields.

### An API to add fields with a string key to the record of the unit of work

* Good, because the code can add any field it wants.
* Bad, because it brings back free field names, which [ADR-0021](0021-log-only-typed-log-events-through-zaclogger.md)
  removed.

### OpenTelemetry spans only

* Good, because the spans already exist when tracing is enabled.
* Bad, because tracing is disabled by default, and spans do not have the fields of the log events.

## More Information

* [ADR-0021](0021-log-only-typed-log-events-through-zaclogger.md): log only typed log events through `ZacLogger`.
* [ADR-0022](0022-mask-personal-data-in-log-records-and-their-fields-with-a-wildfly-logging-filter.md): mask personal
  data in log records and their fields with a WildFly logging filter.
* [Logging sucks](https://loggingsucks.com/): wide events.
* [Logging in ZAC](../../development/logging.md#one-record-per-unit-of-work)
