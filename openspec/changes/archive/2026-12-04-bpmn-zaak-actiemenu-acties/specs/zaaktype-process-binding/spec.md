## MODIFIED Requirements

### Requirement: ZAC sends the automatic confirmation of receipt for both engines

When ZAC creates a zaak from a productaanvraag, the system SHALL send the automatic confirmation of receipt when the
confirmation email parameters of the zaaktype configuration enable it, whatever engine the configuration is bound
to. The system SHALL use the template, the sender and the reply-to that these parameters set. It SHALL send the
confirmation to the email address of the productaanvraag itself, or else to the email address of the initiator. The
system SHALL record on the zaak that the confirmation was sent. For a zaak of a BPMN zaaktype, the system SHALL send
the confirmation only after it has started the process and has marked the productaanvraag as handled. A BPMN process
MAY also send a confirmation email itself, with the template and sender that its process definition sets; when it
sends one with `SendConfirmationEmailDelegate`, the system SHALL record on the zaak that the confirmation was sent.
The system SHALL NOT send the automatic confirmation when the parameters do not enable it, or when it finds no email
address. In both cases it SHALL still create the zaak and start its case or process.

#### Scenario: Productaanvraag for a CMMN zaaktype with an enabled confirmation email
- **GIVEN** a CMMN zaaktype configuration with productaanvraagtype `P` and an enabled confirmation email
- **WHEN** ZAC receives a productaanvraag of type `P` whose initiator has an email address
- **THEN** ZAC sends the confirmation of receipt to that address

#### Scenario: Productaanvraag for a BPMN zaaktype with an enabled confirmation email
- **GIVEN** a BPMN zaaktype configuration with productaanvraagtype `P` and an enabled confirmation email with
  template `T` and sender `S`
- **WHEN** ZAC receives a productaanvraag of type `P` whose initiator has an email address
- **THEN** a zaak is created and a BPMN process is started for it
- **AND** ZAC sends one confirmation of receipt with template `T` from sender `S` to that address
- **AND** the zaak shows that the confirmation of receipt was sent

#### Scenario: Productaanvraag for a BPMN zaaktype
- **GIVEN** a BPMN zaaktype configuration with productaanvraagtype `P`, a disabled confirmation email, and a
  process definition without a confirmation email task
- **WHEN** ZAC receives a productaanvraag of type `P` whose initiator has an email address
- **THEN** a zaak is created and a BPMN process is started for it, and no confirmation email is sent

#### Scenario: Productaanvraag for a BPMN zaaktype without an email address
- **GIVEN** a BPMN zaaktype configuration with productaanvraagtype `P` and an enabled confirmation email
- **WHEN** ZAC receives a productaanvraag of type `P` that has no email address, and whose initiator has none
- **THEN** a zaak is created and a BPMN process is started for it, and no confirmation email is sent

#### Scenario: A BPMN process still sends its own confirmation email
- **GIVEN** a BPMN zaaktype configuration with a disabled confirmation email and a process definition with a
  confirmation email task
- **WHEN** ZAC creates a zaak of that zaaktype from a productaanvraag
- **THEN** the process task sends its confirmation email, as before
- **AND** the zaak shows that the confirmation of receipt was sent

#### Scenario: A BPMN process finds no email address for its confirmation
- **GIVEN** a process definition with a `SendConfirmationEmailDelegate` task
- **AND** a zaak of a zaaktype bound to that process, without zaak-specific contact details and without an initiator
  with an email address
- **WHEN** the process runs that task
- **THEN** no confirmation email is sent, and the zaak shows that the confirmation of receipt was not sent
