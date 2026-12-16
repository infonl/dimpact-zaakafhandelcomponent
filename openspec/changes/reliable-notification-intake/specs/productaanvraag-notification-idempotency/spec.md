# Spec Delta

## ADDED Requirements

### Requirement: A failed productaanvraag releases its claim at once
When handling a productaanvraag fails after ZAC claimed it and before its zaak was created, ZAC SHALL release the
claim at once and SHALL report the productaanvraag handler as failed, so that the handler is retried without waiting
for the staleness period. When handling fails after its zaak was created, ZAC SHALL mark the claim as done, so that a
retry creates no second zaak. When marking the claim as done fails itself, ZAC SHALL keep the claim, so that retries
fail on the held claim until it is stale; a retry after that creates a second zaak, because ZAC does not look in Open
Zaak for a zaak of the productaanvraag. An error in the productaanvraag handler SHALL NOT stop the other handlers of
the notification.

#### Scenario: Open Zaak is down while the zaak is created
- **WHEN** ZAC claims a productaanvraag and creating its zaak fails because Open Zaak does not answer
- **THEN** ZAC releases the claim at once
- **AND** the productaanvraag handler is retried with backoff, claims the productaanvraag again and creates the zaak
  once Open Zaak answers

#### Scenario: Zaak already created when handling fails
- **WHEN** ZAC created the zaak of a productaanvraag and a later step, such as starting its CMMN case or BPMN process,
  fails
- **THEN** ZAC marks the claim as done and logs the failure of the productaanvraag handler
- **AND** a retry of the handler finds the claim done and creates no second zaak

#### Scenario: Marking the claim as done fails after the zaak was created
- **WHEN** ZAC created the zaak of a productaanvraag and marking its claim as done fails
- **THEN** ZAC keeps the claim and the retries of the productaanvraag handler fail on the held claim
- **AND** once the claim is older than `PRODUCTAANVRAAG_CLAIM_TIMEOUT_MINUTES`, a retry claims the productaanvraag
  again and creates a second zaak, and the first zaak stays without a case or process

#### Scenario: Other handlers run after a productaanvraag failure
- **WHEN** the productaanvraag handler fails for an `objecten` / `object` / `create` notification
- **THEN** the other handlers of that notification still run in the same attempt

#### Scenario: Productaanvraag object does not exist
- **WHEN** ZAC claims a productaanvraag whose object cannot be found in the Objects API
- **THEN** ZAC releases the claim, logs that the object was not found, and reports the handler as succeeded, because
  a retry cannot help

#### Scenario: Object is not a productaanvraag Dimpact
- **WHEN** ZAC claims an object that exists in the Objects API but lacks the `bron`, `type` or `aanvraaggegevens` of a
  productaanvraag Dimpact
- **THEN** ZAC releases the claim, creates no zaak and no inbox productaanvraag, and reports the handler as
  succeeded, because a later delivery of the same object cannot change that

## MODIFIED Requirements

### Requirement: Duplicate notifications are acknowledged, not treated as errors

When a notification for a productaanvraag object UUID that is already claimed or already processed is
received, the system SHALL still acknowledge the notification successfully to the caller. When the productaanvraag
is already done, the productaanvraag handler SHALL succeed without doing anything. When another handling holds a
claim that is not stale, the productaanvraag handler SHALL fail, so that the worker retries it with backoff.

#### Scenario: Skipped duplicate still returns a successful response
- **WHEN** `NotificationReceiver` receives a notification whose productaanvraag object UUID is already
  claimed (in progress and not stale) or already marked done
- **THEN** the HTTP response to Open Notificaties is the same successful response as for a newly-handled
  notification, and no exception is raised to the caller

#### Scenario: Productaanvraag already done
- **WHEN** ZAC handles a notification for a productaanvraag object UUID that is already marked done
- **THEN** the productaanvraag handler succeeds and creates no zaak

### Requirement: A stalled claim is automatically reclaimable

If a productaanvraag object UUID was claimed for processing but never marked as completed (for example,
due to a crash or restart during processing), the system SHALL allow that productaanvraag to be reclaimed
and reprocessed after a configurable staleness period (default 10 minutes), without requiring manual
intervention.

#### Scenario: Staleness period is configurable

- **WHEN** the staleness period is set to a non-default value via configuration
- **THEN** the system uses that configured value, instead of the 10-minute default, to decide whether an
  in-progress claim is stale

#### Scenario: Stale in-progress claim is reclaimed
- **WHEN** a productaanvraag object UUID's claim record has status "in progress" and was started longer
  ago than the configured staleness period
- **AND** the productaanvraag handler runs for that same productaanvraag object UUID
- **THEN** the claim is reclaimed and `handleProductaanvraag` processing proceeds for that notification

#### Scenario: Fresh in-progress claim is not reclaimed
- **WHEN** a productaanvraag object UUID's claim record has status "in progress" and was started more
  recently than the configured staleness period
- **AND** the productaanvraag handler runs for that same productaanvraag object UUID
- **THEN** the claim is not reclaimed, no zaak is created, and the handler attempt fails
- **AND** the worker retries the handler with backoff, so that a handling that ZAC interrupted, for example by a
  restart, is picked up once the claim is stale

### Requirement: Idempotency guard is scoped to productaanvraag handling only

The persisted claim/idempotency mechanism SHALL apply only to the productaanvraag handling path
(`ProductaanvraagService.handleProductaanvraag`). It SHALL NOT alter the behavior of other notification
handlers (signaleringen, indexing, inbox documents, Flowable process data, zaaktype configuration, websockets).
A delivery that ZAC recognises as a notification it already received runs no handler at all; that is governed by the
notification intake, not by this guard.

#### Scenario: Other handlers still run on every notification delivery
- **WHEN** ZAC handles a new notification for a productaanvraag object UUID that is already claimed or done,
  for example a second `create` notification with another `aanmaakdatum`
- **THEN** the productaanvraag handler creates no zaak for it, and the other notification handlers (signaleringen,
  indexing, inbox documents, Flowable process data, zaaktype configuration, websockets) still run as normal for that
  notification

#### Scenario: A delivery of the same notification runs no handler
- **WHEN** Open Notificaties delivers a notification that ZAC already received within the last 2 days
- **THEN** no handler runs for that delivery, including the productaanvraag handler
