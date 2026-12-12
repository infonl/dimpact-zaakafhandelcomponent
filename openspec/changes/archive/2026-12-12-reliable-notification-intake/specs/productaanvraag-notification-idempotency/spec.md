# Spec Delta

## ADDED Requirements

### Requirement: A failed productaanvraag releases its claim at once
When handling a productaanvraag fails after ZAC claimed it, ZAC SHALL release the claim at once and SHALL report the
productaanvraag handler as failed, so that the handler is retried without waiting for the staleness period. An error
in the productaanvraag handler SHALL NOT stop the other handlers of the notification.

#### Scenario: Open Zaak is down while the zaak is created
- **WHEN** ZAC claims a productaanvraag and creating its zaak fails because Open Zaak does not answer
- **THEN** ZAC releases the claim at once
- **AND** the productaanvraag handler is retried with backoff, claims the productaanvraag again and creates the zaak
  once Open Zaak answers

#### Scenario: Other handlers run after a productaanvraag failure
- **WHEN** the productaanvraag handler fails for an `objecten` / `object` / `create` notification
- **THEN** the other handlers of that notification still run in the same attempt

#### Scenario: Productaanvraag object does not exist
- **WHEN** ZAC claims a productaanvraag whose object cannot be found in the Objects API
- **THEN** ZAC releases the claim, logs that the object was not found, and reports the handler as succeeded, because
  a retry cannot help

## MODIFIED Requirements

### Requirement: Idempotency guard is scoped to productaanvraag handling only

The persisted claim/idempotency mechanism SHALL apply only to the productaanvraag handling path
(`ProductaanvraagService.handleProductaanvraag`). It SHALL NOT alter the behavior of other notification
handlers (signaleringen, indexing, inbox documents, Flowable process data, zaaktype configuration, websockets).
A delivery that ZAC recognises as a notification it already received runs no handler at all; that is governed by the
notification intake, not by this guard.

#### Scenario: Other handlers still run on every notification delivery
- **WHEN** ZAC handles a new notification for a productaanvraag object UUID that is already claimed or done,
  for example a second `create` notification with another `aanmaakdatum`
- **THEN** the productaanvraag handler skips it and the other notification handlers (signaleringen, indexing,
  inbox documents, Flowable process data, zaaktype configuration, websockets) still run as normal for that
  notification

#### Scenario: A delivery of the same notification runs no handler
- **WHEN** Open Notificaties delivers a notification that ZAC already received within the last 2 days
- **THEN** no handler runs for that delivery, including the productaanvraag handler
