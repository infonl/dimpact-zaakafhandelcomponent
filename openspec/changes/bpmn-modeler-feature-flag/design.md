## Context

ZAC had feature flags before: `FEATURE_FLAG_BPMN_SUPPORT` (#1687, removed in #4973) and `FEATURE_FLAG_PABC_INTEGRATION` (removed in `0dff08222a`). Each was an environment variable with an endpoint under `/rest/configuratie/feature-flags/`. None is left in the code. `.env.example` still lists `FEATURE_FLAG_PABC_SUPPORT`, which no code ever read; this change leaves it alone.

The closest setting today is `BRP_DOELBINDING_PER_ZAAKTYPE`: a deployment-time boolean with a Helm value, a kind mapping, an endpoint `GET /rest/configuratie/brp/doelbinding-setup-enabled` and a frontend query with `staleTime: "static"`. This change follows that setting.

## Goals / Non-Goals

**Goals:** a flag that is off unless a deployment turns it on, and that a client can read.

**Non-Goals:** using the flag in the frontend (menu item, route guard), a generic feature flag mechanism, flags that change at runtime or per user.

## Decisions

### D1: One environment variable per flag, off by default

`ConfigurationService` gets `@ConfigProperty(name = ENV_VAR_FEATURE_FLAG_BPMN_MODELER, defaultValue = "false") val isBpmnModelerEnabled: Boolean`. MicroProfile Config converts only `true` (case-insensitive), `yes`, `y`, `1` and `on` to `true`; everything else is `false`. The name keeps the `FEATURE_FLAG_` prefix of the earlier flags, so a flag is easy to find and to remove.

Alternative: a generic flag service with a list of flags. Rejected: one flag does not justify it, and the earlier flags worked without one.

### D2: Helm value `featureFlags.bpmnModeler`

`values.yaml` gets the top-level `featureFlags` object again, as the PABC flag had it (`featureFlags.pabcIntegration` → `FEATURE_FLAG_PABC_INTEGRATION`, removed in `0dff08222a`). `templates/config.yaml` always writes `FEATURE_FLAG_BPMN_MODELER: {{ (.Values.featureFlags).bpmnModeler | default "false" | quote }}`, like that flag did, but nil-safe: a values file with an empty `featureFlags:` key, for example one left over from the PABC flag, still renders. The chart version goes up one patch version, which `ct lint` requires for a chart change. `README.md` is updated by hand in the helm-docs format; CI checks it with helm-docs.

### D3: On in the local stack and in the integration tests

`scripts/kind/values/zac.yaml` sets `featureFlags.bpmnModeler: true`. `zac-itest.yaml` lies on top of `zac.yaml`, so the integration tests run with the flag on without a change there. `kind_stack.py` gets the tuple `("FEATURE_FLAG_BPMN_MODELER", "featureFlags.bpmnModeler", as_boolean)`, so a developer can turn it off in `.env`. `.env.example` lists `FEATURE_FLAG_BPMN_MODELER=true`: `kind_stack.py` lets a non-empty `.env` value override `zac.yaml`, so `false` there would turn the flag off for everyone who copies the example.

### D4: Endpoint `GET /rest/configuratie/feature-flags/bpmn-modeler`

Returns the boolean, like `brp/doelbinding-setup-enabled`. The path keeps the `feature-flags/` segment of the earlier flags. The endpoint has no policy check, like the other `configuratie` endpoints.

### D5: Frontend query, not yet called

`ConfiguratieService.readBpmnModelerEnabled()` returns `queryOptions` with `staleTime: "static"`, and `read-policy.ts` gets `"/rest/configuratie/feature-flags/bpmn-modeler": { static: STATIC_DEPLOYMENT }`. The POC branch calls it from the admin menu and from a `canMatch` guard.

### D6: The flag value in the startup log

`ZacConfigurationRead` gets a field `isBpmnModelerEnabled`, so the log shows the value a deployment runs with. No new `LogEvent`.

### D7: Tests

- Integration test in `ConfigurationRestServiceTest` (itest): the endpoint returns `true`, because the itest stack turns the flag on. This proves the chain from Helm value to REST response.
- Helm unit test `charts/zac/tests/feature_flags_test.yaml`: the ConfigMap has `FEATURE_FLAG_BPMN_MODELER: "false"` with the default values, `"true"` with `featureFlags.bpmnModeler: true`, and `"false"` with `featureFlags: null`. This proves the default that a deployment gets.
- No Kotlin unit test for the default: the default lives in `@ConfigProperty`, which a unit test does not run. No REST unit test: the itest already covers the one-line mapping.
- No frontend spec: nothing calls `readBpmnModelerEnabled()` yet. The POC branch tests the menu item.

## Risks / Trade-offs

- [`main` has an endpoint and a query that no screen uses until the POC lands.] → Accepted: the flag is small, and the POC uses it in its next step.
- [A short-lived flag that is not removed stays behind in the code, the chart or `.env.example`.] → ADR-0038 records the flag pattern and that the pull request that finishes the feature removes the flag.

## Migration Plan

None. A deployment that does not set the value keeps the flag off. Removing the flag later means removing the items of this change.
