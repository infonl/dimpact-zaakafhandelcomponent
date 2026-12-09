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
* One license policy for the gate and the report
* Free to use, and no extra service account
* Only the dependencies that ZAC ships count, not the build and test tooling

## Considered Options

* GitHub dependency review with a license allowlist, and CycloneDX SBOMs for the report
* Snyk license policies
* Trivy license scanning
* The SBOM export of the GitHub dependency graph for the report

## Decision Outcome

Chosen option: "GitHub dependency review with a license allowlist, and CycloneDX SBOMs for the report", because it
is the only option that gates pull requests and reports the whole project with one free policy.

* `.github/dependency-review-config.yml` is the license policy: the allowlist `allow-licenses` and, per package,
  the reviewed exceptions in `allow-dependencies-licenses`.
* The `Dependency Review` workflow runs `actions/dependency-review-action` with that policy on every pull request and
  in the merge queue. It fails when a pull request adds or changes a runtime dependency whose license is not allowed.
* The same workflow submits the Gradle dependencies to the GitHub dependency graph, on pull requests and on `main`,
  because GitHub does not see them by itself. Only the configurations that ZAC ships are submitted:
  `runtimeClasspath`, `warLib` and `logFilterRuntimeClasspath`.
* The `License Report` workflow runs every week. It creates CycloneDX SBOMs of the shipped Gradle dependencies (the
  `cyclonedxDirectBom` task) and of the npm dependencies without development dependencies (`cyclonedx-npm`), and
  `scripts/github/license-report.py` checks them against the same policy. The report is in the job summary and, with
  the SBOMs, in the artifacts of the run. Trivy lists the licenses of the Docker image for information.

### Consequences

* Good, because a license that is not allowed is found in the pull request that introduces it.
* Good, because the gate and the report use the same policy, and an exception is reviewed in a pull request.
* Good, because the weekly CycloneDX SBOMs are also usable outside of the license check.
* Bad, because the gate uses the license data of GitHub (ClearlyDefined) and the report the license data of the
  packages, so they can disagree about a dependency.
* Bad, because the gate does not fail on a dependency without license data; the weekly report shows it.
* Bad, because pull requests from forks cannot submit the Gradle dependencies, so their Gradle changes are not gated.
* Bad, because the allowlist is a judgement about license compatibility, not legal advice.

### Confirmation

The workflows `.github/workflows/dependency-review.yml` and `.github/workflows/license-report.yml`.

## Pros and Cons of the Options

### GitHub dependency review with a license allowlist, and CycloneDX SBOMs for the report

* Good, because it is free for public repositories and needs no extra service account.
* Good, because the dependency review only reports what a pull request changes.
* Bad, because the Gradle dependencies must be submitted by a workflow.

### Snyk license policies

* Good, because Snyk already scans the dependencies every week (ADR 0004).
* Bad, because license policies are not part of the free plan that ZAC uses.

### Trivy license scanning

* Good, because Trivy already scans the Docker image (ADR 0004) and lists the licenses of the operating system
  packages.
* Bad, because it scans a built image or file system, not the changes of a pull request.

### The SBOM export of the GitHub dependency graph for the report

* Good, because it uses the same license data as the gate.
* Bad, because the synchronous export endpoint was closed on 2026-11-13, and the export does not tell runtime and
  development dependencies apart.

## More Information

* [ADR 0004](0004-use-trivy-for-docker-images-and-snyk-for-dependencies.md) chooses the tools that scan the
  dependencies for vulnerabilities; this ADR adds the check of their licenses.
* [ADR 0009](0009-use-jol-to-measure-the-memory-usage-of-the-ztc-caches.md) accepts JOL, which is licensed under the
  GPL-2.0 with the Classpath exception.
* [Dependency review action](https://github.com/actions/dependency-review-action),
  [Gradle dependency submission](https://github.com/gradle/actions/blob/main/docs/dependency-submission.md),
  [CycloneDX Gradle plugin](https://github.com/CycloneDX/cyclonedx-gradle-plugin) and
  [CycloneDX npm](https://github.com/CycloneDX/cyclonedx-node-npm).
* [EUPL compatible licences](https://interoperable-europe.ec.europa.eu/collection/eupl/matrix-eupl-compatible-open-source-licences).
