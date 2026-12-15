## ADDED Requirements

### Requirement: A user who assigns a zaak to themselves gets no zaak op naam signalering

When ZAC receives a `zaken` notification that a behandelaar rol for a medewerker was created, it SHALL NOT create
a `ZAAK_OP_NAAM` signalering for that medewerker when that medewerker made the write in ZAC that created the rol.
ZAC SHALL take the user who made the write from the writes that ZAC recorded for the notifications about them. ZAC
SHALL then not store a signalering for the dashboard and SHALL NOT send a mail, whatever the signalering settings of
the medewerker. When the rol was created by another user, or ZAC has no recorded write that matches the
notification, ZAC SHALL create the `ZAAK_OP_NAAM` signalering as before. The signalering types other than
`ZAAK_OP_NAAM` SHALL NOT depend on the user who made the write.

#### Scenario: Ken aan mij toe in the zaken werkvoorraad gives no signalering
- **WHEN** behandelaar A, who has dashboard and mail turned on for `ZAAK_OP_NAAM`, assigns a zaak to themselves
  with *Ken aan mij toe* in the zaken werkvoorraad, and ZAC receives the notification that the behandelaar rol of A
  was created
- **THEN** no `ZAAK_OP_NAAM` signalering is stored for A, *Recent aan mij toegewezen zaken* of A does not list the
  zaak, and no mail is sent to A

#### Scenario: Assigning a zaak to yourself on the zaakdetailpagina gives no signalering
- **WHEN** behandelaar A, who has dashboard and mail turned on for `ZAAK_OP_NAAM`, assigns a zaak to themselves on
  the zaakdetailpagina, and ZAC receives the notification that the behandelaar rol of A was created
- **THEN** no `ZAAK_OP_NAAM` signalering is stored for A and no mail is sent to A

#### Scenario: Creating a zaak with yourself as behandelaar gives no signalering
- **WHEN** behandelaar A, who has dashboard and mail turned on for `ZAAK_OP_NAAM`, creates a zaak in ZAC with
  themselves as behandelaar, and ZAC receives the notification that the behandelaar rol of A was created
- **THEN** no `ZAAK_OP_NAAM` signalering is stored for A and no mail is sent to A

#### Scenario: Verdelen zaken to yourself gives no signaleringen
- **WHEN** behandelaar A, who has dashboard and mail turned on for `ZAAK_OP_NAAM`, assigns several zaken to
  themselves with *Verdelen* in the zaken werkvoorraad, and ZAC receives the notifications that the behandelaar
  rollen of A were created
- **THEN** no `ZAAK_OP_NAAM` signalering is stored for A for any of these zaken and no mail is sent to A

#### Scenario: A zaak assigned by another user still gives a signalering
- **WHEN** behandelaar B assigns a zaak to behandelaar A, who has dashboard and mail turned on for `ZAAK_OP_NAAM`,
  and ZAC receives the notification that the behandelaar rol of A was created
- **THEN** a `ZAAK_OP_NAAM` signalering is stored for A, *Recent aan mij toegewezen zaken* of A lists the zaak, and
  A is mailed that the zaak is on their name

#### Scenario: A rol without a matching recorded write still gives a signalering
- **WHEN** ZAC receives the notification that a behandelaar rol for medewerker A was created, and ZAC has no
  recorded write that matches it, because another application or system work created the rol or ZAC no longer
  keeps the write
- **THEN** ZAC creates the `ZAAK_OP_NAAM` signalering for A as before

#### Scenario: Adding a document yourself still gives a document signalering
- **WHEN** behandelaar A, who has dashboard turned on for `ZAAK_DOCUMENT_TOEGEVOEGD`, adds a document to their own
  zaak in ZAC, and ZAC receives the notification that the zaakinformatieobject was created
- **THEN** ZAC creates the `ZAAK_DOCUMENT_TOEGEVOEGD` signalering for A as before
