## Why

The BPMN modeler POC (PZ-13783, OpenSpec change `bpmn-editor-poc`) adds an admin page and a menu item that every beheerder sees. ZAC has no feature flag today, so the POC cannot reach `main` without being visible in production. This change adds a deployment-time flag that the POC can use to hide its page and menu item (PZ-13814).

## What Changes

- A new environment variable `FEATURE_FLAG_BPMN_MODELER`. `true` turns the flag on; unset means off.
- A new Helm value `featureFlags.bpmnModeler`, default `false`, mapped to that variable in the ZAC ConfigMap.
- The local kind stack turns the flag on, so developers and the integration tests run with it on. `.env.example` lists the variable.
- A new REST endpoint `GET /rest/configuratie/feature-flags/bpmn-modeler` that returns the flag as a boolean.
- The frontend gets `ConfiguratieService.readBpmnModelerEnabled()` and a read policy entry for the endpoint. Nothing calls it yet.
- The startup log event `ZacConfigurationRead` gets the flag value.
- No screen changes: no menu item, no route and no guard. The POC branch adds those on top of this change.

## Capabilities

### New Capabilities

- `bpmn-modeler-feature-flag`: a deployment can turn the BPMN modeler on or off, and a client can read whether it is on.

### Modified Capabilities

None.

## Impact

- Backend: `ConfigurationService` (new config property), `ConfigurationRestService` (new endpoint), `ZacConfigurationRead` (new field).
- Helm: `charts/zac/values.yaml`, `templates/config.yaml`, `README.md`, `Chart.yaml` (version bump), and a new helm-unittest suite.
- Local stack: `scripts/kind/kind_stack.py`, `scripts/kind/values/zac.yaml`, `.env.example`.
- Frontend: `configuratie.service.ts`, `shared/http/read-policy.ts`.
- Docs: ADR-0038 'Hide an unfinished feature behind a deployment-time feature flag' and its row in the ADR index.
- Tests: an integration test for the endpoint and a Helm unit test for the default and the mapping.
- No database, policy, Solr or test data script change. The REST path is new, so no script in `scripts/test-data/` is affected.
