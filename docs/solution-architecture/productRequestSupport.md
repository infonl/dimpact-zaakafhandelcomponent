# ZAC productaanvraag support

This page describes the way ZAC supports the product request ('productaanvraag') flow, which is a standardised
cross-component zaakgericht-werken flow allowing applications outside of ZAC to create and start handling a zaak in ZAC.
An example an application that supports creating product requests is Open Formulieren, where you are able 
to create and configure a citizen-facing form in such a way that a product request is created on submitting.

ZAC listens for any newly created product requests (using Open Notifications as notification service), 
and if there is a zaaktype configured to handle a new product request (using zaakafhandelparameters), 
it will automatically create a zaak in Open Zaak based on the submitted product request data and start the
configured CMMN model or BPMN process for handling the zaak.

## Zaak product request flow from Open Formulieren

A typical product request flow involves Open Formulieren, but is nearly identical when the product requests 
originates from a different product than Open Formulieren. It works as follows:

1. A citizen submits a specific productaanvraag form (also known as a 'zaak start formulier') in Open Formulieren.
On submitting this form Open Formulieren creates a product request using the following flow:
   1. The completed form is saved as a PDF document in the ZGW document management system used (typically Open Zaak).
   2. Any uploaded attachments in the form are also saved as separate documents in Open Zaak.
   3. The content of the form is also saved in a structured format (JSON) as _Product Request_ in Objecten.
      1. The BSN obtained via DigiD from the citizen or KVK data in case of a company is also stored in the product request.
   Creating the Product Request object in Objecten ensures that a notification is sent to Open Notifications.
   Note that Open Formulieren does not make a request to Objecttypes in this scenario.
2. ZAC has a subscription to these Product Request notifications, which means that Open Notifications forwards the notification to ZAC.
After receiving the notification of creating a new Product Request, the following happens in ZAC:
   1. ZAC claims the Product Request (see [Handling redelivered notifications](#handling-redelivered-notifications) below).
      If the claim is rejected, handling stops here without creating a zaak. When another handling still holds the
      claim, the attempt fails, so that the worker tries it again later.
   2. The Product Request is retrieved from Objecten.
   3. Based on the type of Product Request, the zaaktype is determined, and a zaak is created in Open Zaak.
      Note that this entails multiple requests to Open Zaak to create the related zaak data like zaakrollen and such.
      For simplicity, this is not shown in the diagram.
   4. The Product Request is linked to the zaak.
   5. The existing PDF document of the completed form is linked to the zaak in Open Zaak.
   6. Any attachments uploaded with the form are also linked as documents to the zaak in Open Zaak.
   7. The BSN or Chamber of Commerce number from the Product Request is used to link a Role of the type Applicant to the zaak. The BSN or establishment number is stored with the Role.
   8. A CMMN Case or BPMN process is started for the zaak.
      1. If a CMMN mapping for the Product Request type exists (via zaak handling parameters), a CMMN Case is started for the zaak.
      2. If a BPMN mapping for the Product Request type exists (via a configured BPMN process for the zaak type), a BPMN process is started for the zaak.
      3. If both CMMN and BPMN are defined for the same Product Request type, CMMN takes precedence: the CMMN Case is started, and the BPMN mapping is ignored (a warning is logged).

      For both CMMN and BPMN processes, ZAC checks in Open Klant if it can find a Klantcontact linked to the Product Request form.
      If there is one, it will use the first linked email address in Digitaal Adres for email communication. It will then also
      link the klantcontact to the newly created zaak.
      For both CMMN and BPMN, it will try to send a confirmation mail (if configured in the zaaktype configuration) to
      either the request specific email address or to the email address linked to the initiator of the zaak. For BPMN,
      it sends the confirmation mail after it has started the process.

This flow is visualised in the following sequence diagram:

```mermaid
sequenceDiagram
    actor Citizen
    box ZAC landscape
    participant OpenFormulieren
    participant Objecten
    participant OpenKlant
    participant OpenZaak
    participant OpenNotificaties
    participant ZAC
    end

    Citizen->>+OpenFormulieren: Submit 'case request' form
    OpenFormulieren->>+OpenZaak: Store submitted form as PDF
    OpenFormulieren->>+OpenZaak: Store any uploaded attachments in the form as documents
    OpenFormulieren->>+Objecten: Store submitted form data as product request
    Objecten->>-OpenNotificaties: Send notification "product request created"
    OpenNotificaties->>+ZAC: Send notification "product request created"
    ZAC->>+Objecten: Retrieve product request
    alt CMMN configured (or both CMMN & BPMN)
        ZAC->>+OpenZaak: Create case
        ZAC->>+ZAC: Start CMMN case
        ZAC->>+OpenZaak: Link product request to case
        ZAC->>+OpenZaak: Link submitted form PDF document to case
        ZAC->>+OpenZaak: Link any uploaded attachments (documents) to case
        ZAC->>+OpenZaak: Link any stakeholders ('betrokkenen') to case, including the initiator
        ZAC->>+OpenKlant: Retrieve request specific contact details
        ZAC->>+OpenKlant: Link request specific contact details to newly created zaak
        ZAC->>+ZAC: Send confirmation mail
    else BPMN configured only
        ZAC->>+OpenZaak: Create case
        ZAC->>+OpenZaak: Link product request to case
        ZAC->>+OpenZaak: Link submitted form PDF document to case
        ZAC->>+OpenZaak: Link any uploaded attachments (documents) to case
        ZAC->>+OpenZaak: Link any stakeholders ('betrokkenen') to case, including the initiator
        ZAC->>+OpenKlant: Retrieve request specific contact details
        ZAC->>+OpenKlant: Link request specific contact details to newly created zaak
        ZAC->>+ZAC: Start BPMN process
        ZAC->>+ZAC: Send confirmation mail
    else no mapping
        ZAC->>+ZAC: Register inbox product request (no case started)
    end
```

## Handling redelivered notifications

Open Notifications guarantees at-least-once delivery, and ZAC stores each notification before it handles it
([ADR 0031](decisions/0031-store-a-received-notification-before-handling-it-and-retry-each-handler-on-its-own.md)).
ZAC recognises a second delivery of the same notification and does not store it again. Still, the productaanvraag
handler can run more than once for one Product Request: when it is retried after a failure, or when the Product Request
arrives in two notifications. Without a guard, that would create a second zaak, a second CMMN case or BPMN process and a
second confirmation email for the same Product Request.

To prevent this, ZAC keeps a claim per Product Request object in its own database, in the
`verwerkte_productaanvraag` table:

1. Before doing any work, ZAC claims the Product Request object UUID. The claim is a single atomic upsert, so of two
   notifications arriving at the same time - whether on the same ZAC instance or on two different ones - only one can
   win the claim. The loser finds the claim held by the other handling: its attempt fails without doing any work, and
   the worker tries it again with backoff. A handling that finds the claim `DONE` does nothing and counts as handled.
2. The claim is set to `DONE` as soon as the zaak has been created and its CMMN case or BPMN process has been started,
   and for Product Requests without a zaaktype mapping as soon as the inbox product request has been registered.
   Setting up the zaak - document pairing, role assignment, linking stakeholders and contact details - runs at a
   different point for each process engine:
   - **CMMN**: create zaak → start case → set claim to `DONE` → set up zaak → send confirmation email.
     A CMMN case does not use the result of setting up the zaak, so ZAC starts the case and sets the claim to `DONE`
     first. This keeps the window in which an interrupted handling creates a second zaak as small as possible. The
     set-up and the confirmation email run after that point and do not affect the claim, so if they are interrupted,
     ZAC does not handle the Product Request again.
   - **BPMN**: create zaak → set up zaak → start process → set claim to `DONE` → send confirmation email.
     A BPMN process can use the initiator and the request specific contact details of the zaak, for example to send
     a confirmation email itself. So ZAC sets up the zaak before it starts the process, and the set-up runs before
     the claim is set to `DONE`. ZAC sends its own confirmation email last: it records the sending on the process
     instance, which exists only once the process has started, and if sending is interrupted, ZAC does not handle the
     Product Request again.
3. When the handling fails before the zaak is created, ZAC releases the claim, so that the next attempt of the worker
   starts over. A missing Product Request object counts as handled.
4. A claim that was taken but never set to `DONE`, for example because ZAC was restarted halfway through, is reclaimed
   by a later attempt once it is older than `PRODUCTAANVRAAG_CLAIM_TIMEOUT_MINUTES` (10 minutes by default,
   configurable through the ZAC Helm chart). Handling then simply starts over, without manual intervention.
   The worker takes such a notification over after its lease of 5 minutes ends, before the claim is stale. Its
   attempts fail on the held claim and are retried with backoff until the claim is stale.
   If the handling was interrupted after the zaak had been created, starting over creates a new zaak, and the earlier
   zaak stays without a case or process.
   A claim is released only by the handling that took it: the release checks the time at which the claim was taken. A
   handling that ran longer than the timeout therefore cannot release the claim of the handling that took over.

When handling fails with an error instead of being interrupted, ZAC logs the error and the worker tries the
productaanvraag handler again with backoff:
- When the error happens before the zaak is created, ZAC releases the claim at once, so that the next attempt claims
  the Product Request again and creates the zaak. This includes the case in which Open Zaak created the zaak but ZAC
  did not get the answer, for example because of a read timeout: ZAC cannot tell that case apart, so the next attempt
  creates a second zaak, and the first stays without a case or process. That is accepted: a zaak too many is better
  for the citizen than no zaak, and closing the gap would need ZAC to look in Open Zaak for a zaak of the Product
  Request before it creates one.
- When the error happens after the zaak is created - while starting the case or process, or while setting up a BPMN
  zaak - ZAC still sets the claim to `DONE`, because handling the Product Request again would create a second zaak.
  The next attempt finds the claim done and does nothing. The zaak then stays without a case or process, or without
  part of its set-up, and the logged error tells which.
- When setting the claim to `DONE` itself fails after the zaak is created, ZAC keeps the claim instead of releasing it,
  so that the next attempt fails on the held claim instead of creating a second zaak at once. Once the claim is older
  than the timeout, a later attempt reclaims it and creates a second zaak, because ZAC does not look in Open Zaak for
  a zaak of the Product Request.
- A Product Request object that does not exist, or that is not a Product Request Dimpact, has its claim released and
  is acknowledged, because a later delivery cannot change that.

