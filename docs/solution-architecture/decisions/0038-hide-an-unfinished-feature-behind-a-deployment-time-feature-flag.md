---
status: accepted
date: 2026-12-16
decision-makers: Team Genève
tags: [configuration, helm, backend, frontend]
---

# Hide an unfinished feature behind a deployment-time feature flag

## Context and Problem Statement

A feature that takes longer than one pull request, such as the BPMN modeler POC ([PZ-13783](https://dimpact.atlassian.net/browse/PZ-13783)), shows up for every user as soon as it is merged into `main`. ZAC had feature flags before (`FEATURE_FLAG_BPMN_SUPPORT`, `FEATURE_FLAG_PABC_INTEGRATION`), but they were removed with their features and their form was never recorded. How does ZAC keep an unfinished feature out of sight on `main`, and how does it get rid of the flag afterwards ([PZ-13814](https://dimpact.atlassian.net/browse/PZ-13814))?

## Decision Drivers

* An unfinished feature can be merged into `main` without production users seeing it.
* A developer and the integration tests can run with the feature on.
* A flag lives a few months at most and leaves nothing behind when it goes.

## Considered Options

* A deployment-time feature flag per feature
* Keep the feature on its branch until it is finished
* Merge the feature and show it to everyone

## Decision Outcome

Chosen option: "A deployment-time feature flag per feature", because it is the only option that lets the feature reach `main` and stay hidden in production.

* Each flag is an environment variable `FEATURE_FLAG_<NAME>`, read with `@ConfigProperty` and `defaultValue = "false"`, so a deployment that does not set it keeps the feature off.
* The Helm chart sets it from `featureFlags.<name>` (default `false`) in `values.yaml`, mapped in `templates/config.yaml`.
* The local kind stack turns it on in `scripts/kind/values/zac.yaml`, so developers and the integration tests run with the feature on.
* The frontend reads it from `GET /rest/configuratie/feature-flags/<name>`, with `staleTime: "static"`.
* The pull request that finishes the feature removes the flag everywhere: code, Helm, kind, `.env.example` and tests.

### Consequences

* Good, because a long-running feature is merged in small pull requests and its code stays on `main`.
* Good, because the integration tests prove the feature with the flag on, like every other feature.
* Bad, because a flag that is not removed stays in the code, the chart and `.env.example`; `.env.example` still lists `FEATURE_FLAG_PABC_SUPPORT`, which no code reads.
* Bad, because a deployment changes a flag only with a restart.

### Confirmation

Not checked automatically.

## Pros and Cons of the Options

### A deployment-time feature flag per feature

* Good, because it needs no new library, service or database table.
* Bad, because each flag touches backend, Helm, kind and frontend, and so does its removal.

### Keep the feature on its branch until it is finished

* Good, because `main` has no flag and no unfinished code.
* Bad, because a long-lived branch has to be rebased on `main` again and again, and is reviewed in one large pull request at the end.

### Merge the feature and show it to everyone

* Good, because it needs nothing extra.
* Bad, because production users see and use a feature that is not finished.

## More Information

The OpenSpec change `bpmn-modeler-feature-flag` adds `FEATURE_FLAG_BPMN_MODELER`. The earlier flags were added in #1687 and removed in #4973 (`FEATURE_FLAG_BPMN_SUPPORT`), and removed in `0dff08222a` (`FEATURE_FLAG_PABC_INTEGRATION`).
