# Testing strategy

This file decides **where** a test goes. [testing.md](testing.md) tells you **how** to run each kind of test.

The source of this strategy is the Confluence page
[(proposal) Testing strategy ZAC](https://dimpact.atlassian.net/wiki/spaces/PZW/pages/1325006859/proposal+Testing+strategy+ZAC).
The page is still a proposal. This file contains the parts that apply to each change. When the page changes, update
this file in the same way.

## The rule

Test every behaviour once, at the lowest layer that can catch it.

- Business rules go in integration tests (itests).
- Screen behaviour goes in Angular specs.
- Rights go in OPA policy tests, plus one itest that proves the server calls the policy.
- End-to-end (E2E) journeys prove only that the parts work together.

## Principles

1. **One owner per behaviour.** Exactly one layer proves a behaviour. Higher layers can pass through it, but they do
   not prove it again.
2. **E2E proves the chain, not the rules.** A journey goes through Keycloak, Angular, ZAC, Open Zaak, Solr, Flowable
   and mail. Write journeys, not one scenario for each checklist row.
3. **Test a rule where it is enforced.** Test business rules on the server. If only the UI enforces a rule, a user
   can bypass it through the API and an E2E test still passes. Move the rule to the server.
4. **UI behaviour belongs in Angular specs.** This includes required fields, defaults, icons, and the buttons that
   show in each state.
5. **Push failures down.** If a journey fails for a reason that a lower test can catch, write that lower test first.
   Then fix the code.
6. **Use a throwaway stack by default.** Tests create their own data on a stack that starts empty. Only scenarios
   that need a real external system run on a shared environment, at night.
7. **Gherkin only at the top.** Feature files are for the journeys that testers and the product owner read. Lower
   layers document behaviour with descriptive test names.
8. **Outages, loads and upgrades need their own tests.** A functional E2E run cannot test them.
9. **Test environments and setups where they live.** SSO, the real connections and the configuration of a
   municipality are checked after deployment and in acceptance.

## What each layer owns

ZAC mostly connects other systems, so most of its risk is where the server talks to them. The integration tests are
the backbone of the pyramid.

| Layer | Owns | Does not own | Tooling | Location |
|---|---|---|---|---|
| Static | Type errors, lint rules, contract drift between backend and frontend | Behaviour | TypeScript strict, ESLint, detekt, OpenAPI generator | — |
| Unit | Calculations and converters, for example the date shifts of a suspension | Anything that needs a real ZGW API | Kotest, MockK | `src/test/kotlin` |
| Policy | Who can do what, in which state | Whether the server calls the policy (that is an itest) | `opa test` | `src/main/resources/policies` |
| Component | What the screen shows and allows | Server rules | Jest, Testing Library | `src/main/app/src/**/*.spec.ts` |
| Integration | Business rules over real ZGW APIs: status changes, dates, links, documents, mail, notifications, outages, upgrades. That the server enforces each right. | Browser and UI | Kotest over the kind stack, WireMock, GreenMail | `src/itest/kotlin` |
| E2E journeys | The chain from the browser to Open Zaak: login, screens, task forms, search index, mail delivery | Rules and field-level checks | Playwright, playwright-bdd | `src/e2e` |
| Live and environment | The real Open Formulieren and SmartDocuments, SSO, connectivity of each environment | ZAC logic | Playwright (`@live-env-only`), checks after each deployment | `src/e2e` |
| Exploratory and acceptance | What changed in this release, Office editing, visual and accessibility pass, municipality setups | Regression | People | — |

## Choose the layer

Answer these questions in this order. Stop at the first "yes".

1. Is it the configuration of one municipality? → Municipality acceptance. Not our test.
2. Does it need a real external system or a specific environment (SSO, the real BRP)? → Environment check or a
   live nightly scenario (`@live-env-only`).
3. Is it about speed, outages or upgrades? → Load test, fault-injection integration test or upgrade test.
4. Is it about who can do what? → OPA policy test, **and** an itest that proves the server enforces it (expect
   `HTTP_FORBIDDEN` for a user without the right).
5. Is it a business rule, a status change, a calculation, or data that the server stores? → Integration test. Use
   a unit test when the logic needs no real system.
6. Is it only about what the screen shows or allows? → Angular spec.
7. Does it need the browser, Keycloak and the backend together? → E2E. Extend an existing journey before you add a
   new one.

## Check a test against the strategy

Use these terms when you review or audit tests:

| Finding | Meaning | Usual fix |
|---|---|---|
| `missing-owner` | No layer proves a behaviour, or only a mocked test proves behaviour that depends on a real system. | Add the test at the owning layer. |
| `duplicate` | A higher layer proves a rule again that a lower layer already owns. | Remove the check from the higher layer. Keep the lower one. |
| `wrong-tooling` | The test is at the right layer but ignores its conventions: it reads component internals, wires real collaborators into a unit test, or has the wrong name. | Rewrite the test with the conventions of its layer. |
| `policy-not-called` | An OPA test proves a right, but no itest proves that the endpoint refuses a user without it. | Add an itest `when` that expects `HTTP_FORBIDDEN`. |

The conventions of each layer are in [kotlin-tests.md](../../.claude/rules/kotlin-tests.md) and
[angular-specs.md](../../.claude/rules/angular-specs.md).

## E2E journeys

| ID | Journey | Role | What only this journey proves | Runs |
|---|---|---|---|---|
| J1 | Inloggen en uitloggen | none | Keycloak OIDC in a real browser; logout ends the session | Every PR, nightly |
| J2 | Zaak aanmaken (initiator: persoon / bedrijf) | behandelaar | BRP, KvK and BAG lookups in the form; the zaak opens in intake and shows in the werkvoorraad through Solr | Every PR, nightly |
| J3 | Intake: aanvullende informatie, opschorten, verlengen | behandelaar | A CMMN task changes the status and deadlines on screen; the history shows each step | Every PR, nightly |
| J4 | Documenten en ontvangstbevestiging | behandelaar | Upload; the mail arrives and its PDF is stored at the zaak; the verzonden indicatie | Every PR, nightly |
| J5 | Taak afhandelen | behandelaar | A CMMN task form renders and completes | Every PR, nightly |
| J6 | Zaken koppelen | behandelaar | Hoofdzaak and deelzaak show on both sides; the order in which they can be closed | Every PR, nightly |
| J7 | Besluit, afhandelen, heropenen | behandelaar | End of the lifecycle; the afgehandelde zaken list | Every PR, nightly |
| J8 | Werkvoorraad verdelen en vrijgeven | coordinator, behandelaar | Bulk actions; the lists update over the websocket | Every PR, nightly |
| J9 | Zaakafhandelparameters | beheerder | The admin form saves the parameters; new zaken follow them | Every PR, nightly |
| J10 | BPMN-proces | behandelaar | form.io task forms from the start of the process to "Afgerond" | Every PR, nightly |
| J11 | Productaanvraag via de inbox | behandelaar | An unknown productaanvraag becomes a zaak | Every PR, nightly |
| L1 | Open Formulieren (live) | behandelaar | A real form submission becomes a zaak | Nightly |
| L2 | SmartDocuments (live) | behandelaar | The real wizard creates a document | Nightly |

### Journey conventions

[src/e2e/README.md](../../src/e2e/README.md) holds the conventions, tags and test data rules that the suite
implements. Of these, the strategy requires:

- `Given` steps set up data through the API. `When` steps act through the UI. `Then` steps check the UI.
- A journey checks that screens, rows and steps exist and are in the correct order. It does not recalculate dates
  or check field-level rules, because those have an owner below E2E.
- Each journey creates its own data, so journeys can run in any order and in parallel.
- A scenario that needs a real external system has the tag `@live-env-only`.
- A journey takes 2 minutes or less.

## Out of scope

These are owned by other parties. Do not write ZAC tests for them:

- PodiumD chain tests, such as form to ZAC and portal to ZAC (the PodiumD integration team).
- The configuration of a municipality: BPMN processes, SmartDocuments templates, zaaktypes (the municipality, in
  its acceptance environment).
- Connectivity and SSO of each environment (the environment owner, after each deployment).
- Performance of other PodiumD components.

## Manual testing

These items stay manual:

- Exploratory testing of what changed in the release, based on the changelog.
- Editing a document directly in Office.
- Signing in through the IdP of the municipality (SSO through AD) after each deployment.
- A short visual and accessibility pass.
- Municipality-specific setup: BPMN processes, SmartDocuments templates, zaaktypes.
