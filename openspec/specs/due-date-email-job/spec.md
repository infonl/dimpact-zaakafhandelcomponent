# due-date-email-job Specification

## Purpose

Defines the nightly job that e-mails users about zaken and taken whose due date is near or past. It also defines how
the job deals with a zaak or taak that it cannot read, so that one bad item never stops the e-mails for the others.

## Requirements

### Requirement: The job skips a zaak that no longer exists and goes on
When the due-date job cannot read a zaak because it no longer exists in Open Zaak, the job SHALL skip that zaak and
its taken, log this without personal data, and go on with the next zaak or taak.

#### Scenario: Zaak deleted but still in the search index
- **WHEN** the job finds a zaak in the search index whose due date is near, and the zaak was deleted in Open Zaak
- **THEN** the job sends no e-mail for that zaak, logs that it skipped it, and sends the e-mails for the other zaken

#### Scenario: Taak of a deleted zaak
- **WHEN** the job finds an open taak whose due date is near, and its zaak was deleted in Open Zaak
- **THEN** the job sends no e-mail for that taak and sends the e-mails for the other taken

### Requirement: An error for one item does not stop the job
When sending the e-mail for one zaak or taak fails for any other reason, the job SHALL log the failure and go on with
the next item. It SHALL report at the end how many items it sent, skipped and failed.

#### Scenario: Mail server refuses one e-mail
- **WHEN** sending the e-mail for one zaak fails
- **THEN** the job still sends the e-mails for the other zaken and for the taken
- **AND** the job reports one failed item
- **AND** the job does not record the e-mail as sent, so that the next run sends it again

### Requirement: A sent e-mail stays recorded when a later item fails
The job SHALL record each e-mail it sent in its own transaction. A failure for a later item SHALL NOT undo the record
of an e-mail that was already sent, so that the next run does not send it again.

#### Scenario: Failure after some e-mails were sent
- **WHEN** the job sent e-mails for zaken A and B and then fails on zaak C
- **THEN** the records of the e-mails for A and B are kept
- **AND** the next run sends no second e-mail for A or B
