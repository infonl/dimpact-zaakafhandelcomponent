## ADDED Requirements

### Requirement: The BPMN modeler is off unless the deployment turns it on

ZAC SHALL treat the BPMN modeler as turned off unless the environment variable `FEATURE_FLAG_BPMN_MODELER` is `true`. The Helm chart SHALL set the variable from the value `featureFlags.bpmnModeler`, which defaults to `false`.

#### Scenario: Helm chart with default values
- **GIVEN** the Helm chart installed with its default values
- **WHEN** ZAC starts
- **THEN** `FEATURE_FLAG_BPMN_MODELER` is `false`

#### Scenario: Helm chart with the flag turned on
- **GIVEN** the Helm chart installed with `featureFlags.bpmnModeler: true`
- **WHEN** ZAC starts
- **THEN** `FEATURE_FLAG_BPMN_MODELER` is `true`

### Requirement: A client can read whether the BPMN modeler is on

ZAC SHALL return the value of the flag as a JSON boolean from `GET /rest/configuratie/feature-flags/bpmn-modeler`, to every logged-in user.

#### Scenario: Reading the flag when it is on
- **GIVEN** ZAC runs with `FEATURE_FLAG_BPMN_MODELER` set to `true`
- **WHEN** a logged-in user reads `GET /rest/configuratie/feature-flags/bpmn-modeler`
- **THEN** ZAC returns `true`
