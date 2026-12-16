---
status: proposed
date: 2026-12-09
decision-makers: Team Genève
tags: [licensing, ci, dependencies]
---

# Check the licenses of dependencies in pull requests and report them every week

## Context and Problem Statement

ZAC is licensed under the EUPL-1.2-or-later and distributes its dependencies in the WAR, in the frontend bundle and
in the Docker image. A dependency with a license that is incompatible with the EUPL, such as the GPL without a
linking exception or a license that is not open source, must not reach a release. Nothing checks the licenses of the
dependencies today, and Renovate adds and updates dependencies every day. How do we keep the licenses compliant, and
how do we see the licenses of the whole project?
([PZ-13753](https://dimpact.atlassian.net/browse/PZ-13753))

## Decision Drivers

* Stop a pull request that introduces a dependency with a license that is not allowed, before it is merged
* A report of the licenses of all dependencies that ZAC ships, backend and frontend
* One license policy and one source of license data for the gate and the report
* Few false alarms, so that a failing check means a license to review
* Free to use, and no extra service account
* Only the dependencies that ZAC ships count, not the build and test tooling

## Considered Options

* The declared licenses from CycloneDX SBOMs, checked against a license policy in the repository
* GitHub dependency review with a license allowlist
* Snyk license policies
* Trivy license scanning

## Decision Outcome

Chosen option: "The declared licenses from CycloneDX SBOMs, checked against a license policy in the repository",
because it is the only option that gates pull requests and reports the whole project with one free policy, without
false alarms on the Jakarta EE, Jetty and JAXB dependencies.

* `.github/license-policy.yml` is the license policy: the allowlist `allow-licenses` and, per package and version,
  the reviewed exceptions in `allow-dependencies-licenses`, each with the reviewed license and the reason.
* The `License Check` workflow creates CycloneDX SBOMs of the shipped Gradle dependencies (the `cyclonedxDirectBom`
  task, with the configurations `runtimeClasspath`, `warLib` and `logFilterRuntimeClasspath`) and of the npm
  dependencies without development dependencies (`cyclonedx-npm`). `scripts/github/license-report.py` checks the
  licenses that the dependencies declare against the policy.
* It runs on pull requests that change the dependencies or the license check, in the merge queue and every week, and
  fails when a dependency has a license that is not allowed or no license that it can check. The report is in the
  job summary and, with the SBOMs, in the artifacts of the run.
* Every week Trivy also lists the licenses of the Docker image, which holds WildFly and the operating system
  packages, for information.
* The `Dependency Review` workflow checks vulnerabilities only; its license check is switched off.

### Consequences

* Good, because a license that is not allowed is found in the pull request that introduces it.
* Good, because the gate and the report use the same policy and the same license data, and an exception is reviewed
  in a pull request.
* Good, because the CycloneDX SBOMs are also usable outside of the license check.
* Bad, because the check relies on the license that a package declares, which can be missing or wrong. A wrong
  declaration needs an exception, and an exception for one version must be reviewed again when the version changes.
* Bad, because the check covers the whole project, so a pull request that changes dependencies also fails on an
  existing dependency without an allowed license.
* Bad, because the allowlist is a judgement about license compatibility, not legal advice.

### Confirmation

The workflow `.github/workflows/license-check.yml`.

## Pros and Cons of the Options

### The declared licenses from CycloneDX SBOMs, checked against a license policy in the repository

* Good, because the licenses are those that the authors declare in the POM or `package.json`.
* Good, because it is free and runs in our own workflows.
* Bad, because it needs a Gradle plugin, an npm tool and a script of our own.

### GitHub dependency review with a license allowlist

* Good, because it is free for public repositories and only reports what a pull request changes.
* Bad, because its license data from ClearlyDefined joins every license found in any file of the sources with `AND`.
  On its first run it reported 38 shipped dependencies as incompatible, among which the Jakarta EE APIs, Jetty,
  JAXB and Spring, whose declared licenses are allowed.
* Bad, because the Gradle dependencies must be submitted by a workflow, and a pull request is only compared after
  its base commit on `main` has been submitted.

### Snyk license policies

* Good, because Snyk already scans the dependencies every week (ADR 0004).
* Bad, because license policies are not part of the free plan that ZAC uses.

### Trivy license scanning

* Good, because Trivy already scans the Docker image (ADR 0004) and lists the licenses of the operating system
  packages.
* Bad, because it scans a built image or file system, not the changes of a pull request.

## More Information

* [ADR 0004](0004-use-trivy-for-docker-images-and-snyk-for-dependencies.md) chooses the tools that scan the
  dependencies for vulnerabilities; this ADR adds the check of their licenses.
* [ADR 0009](0009-use-jol-to-measure-the-memory-usage-of-the-ztc-caches.md) accepts JOL, which is licensed under the
  GPL-2.0 with the Classpath exception.
* [CycloneDX Gradle plugin](https://github.com/CycloneDX/cyclonedx-gradle-plugin),
  [CycloneDX npm](https://github.com/CycloneDX/cyclonedx-node-npm) and
  [dependency review action](https://github.com/actions/dependency-review-action).
* [EUPL compatible licences](https://interoperable-europe.ec.europa.eu/collection/eupl/matrix-eupl-compatible-open-source-licences).
