## 1. Backend

- [x] 1.1 `ConfigurationService`: config property `FEATURE_FLAG_BPMN_MODELER` (default `false`) as `val isBpmnModelerEnabled`
- [x] 1.2 `ZacConfigurationRead`: field `isBpmnModelerEnabled`, filled in `ConfigurationService.onStartup`
- [x] 1.3 `ConfigurationRestService`: `GET feature-flags/bpmn-modeler`
- [x] 1.4 Integration test in `ConfigurationRestServiceTest` (itest): the endpoint returns `true`

## 2. Helm

- [x] 2.1 `values.yaml`: `featureFlags.bpmnModeler: false` with a `# --` doc comment
- [x] 2.2 `templates/config.yaml`: map `FEATURE_FLAG_BPMN_MODELER` nil-safe
- [x] 2.3 `README.md`: row for `featureFlags.bpmnModeler`; `Chart.yaml` and README badge one patch version up
- [x] 2.4 `tests/feature_flags_test.yaml`: default `"false"`, `"true"` when set, `"false"` with `featureFlags: null`

## 3. Local stack

- [x] 3.1 `scripts/kind/values/zac.yaml`: `featureFlags.bpmnModeler: true`
- [x] 3.2 `scripts/kind/kind_stack.py`: tuple for `FEATURE_FLAG_BPMN_MODELER`
- [x] 3.3 `.env.example`: `FEATURE_FLAG_BPMN_MODELER=true` with a comment

## 4. Frontend

- [x] 4.1 `read-policy.ts`: static entry for `/rest/configuratie/feature-flags/bpmn-modeler`
- [x] 4.2 `ConfiguratieService.readBpmnModelerEnabled()` with `staleTime: "static"`

## 5. Verify

- [x] 5.1 `./gradlew spotlessApply detektApply` and `./gradlew detekt`
- [x] 5.2 `./gradlew generateOpenApiSpec`, then `npx tsc --project . --noEmit` and `eslint` on the changed frontend files
- [x] 5.3 `helm unittest charts/zac`
- [x] 5.4 `./gradlew itest --tests "nl.info.zac.itest.ConfigurationRestServiceTest"`
