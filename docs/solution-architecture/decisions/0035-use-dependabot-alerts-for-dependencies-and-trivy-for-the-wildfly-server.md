---
status: accepted
date: 2026-12-17
decision-makers: Team Genève
tags: [security, ci, dependencies]
---

# Use Dependabot alerts for the dependencies and Trivy for the WildFly server

## Context and Problem Statement

Three tools scanned the dependencies of ZAC on a schedule and reported the same vulnerabilities under different rule
IDs in the GitHub Security tab: Snyk (ADR 0004) every week, and OWASP Dependency-Check and `npm audit` every day. The
Gradle scan of Snyk had failed since 22 November 2026 because its Docker image runs JDK 21. OWASP Dependency-Check
matches vulnerabilities to libraries by CPE and missed the high vulnerabilities of `tools.jackson.core` 3.0.1, and it
needed its own NVD database workflow on a self-hosted runner. None of them scanned the 497 libraries of the WildFly
server that the bootable JAR contains. Which tools report the vulnerabilities of the libraries that ZAC ships? See
[PZ-13815](https://dimpact.atlassian.net/browse/PZ-13815).

## Decision Drivers

* Every library in the ZAC Docker image is checked for known vulnerabilities, including the WildFly server
* The alerts follow `main` and new advisories, without a scheduled scan that is out of date
* One alert per vulnerability, not one per tool
* Free to use, without infrastructure of our own

## Considered Options

* Dependabot alerts with Gradle dependency submission, and Trivy for the WildFly server
* Snyk
* OWASP Dependency-Check and `npm audit`

## Decision Outcome

Chosen option: "Dependabot alerts with Gradle dependency submission, and Trivy for the WildFly server", because it is
the only option that covers every library in the image and follows `main` without a scheduled scan.

* The `Dependency Review` workflow submits the Gradle dependencies that ZAC ships to the GitHub dependency graph on
  every push to `main`. GitHub reads the npm, Python and GitHub Actions dependencies itself.
* Dependabot alerts report the vulnerabilities of these dependencies as soon as an advisory is published. Dependabot
  does not create pull requests: Renovate makes all updates (ADR 0005).
* The `Dependency Review` workflow fails a pull request that adds a dependency with a known high or critical
  vulnerability.
* The `Trivy Docker image scan` workflow (ADR 0034) unpacks the WildFly server from the bootable JAR and scans its
  libraries for critical and high vulnerabilities, in the code scanning category `trivy-wildfly-server`.
* The `Security alerts summary` workflow posts the open Dependabot and code scanning alerts per severity to Slack
  every morning.
* Snyk, OWASP Dependency-Check and `npm audit` are removed.

### Consequences

* Good, because the libraries of the WildFly server are scanned for the first time.
* Good, because Dependabot alerts appear as soon as an advisory is published, without waiting for a scan.
* Good, because no NVD database, self-hosted runner, Snyk token or NVD API key has to be maintained.
* Bad, because the vulnerabilities are in two places: the dependencies of ZAC under Dependabot, and the WildFly
  server and the Docker images under code scanning.
* Bad, because an accepted risk is now dismissed in Dependabot or code scanning, with its reason, instead of in a
  suppression file under version control.

### Confirmation

The workflows `.github/workflows/dependency-review.yml`, `.github/workflows/trivy-docker-image-scan.yml` and
`.github/workflows/security-alerts-summary.yml`, and Dependabot alerts in the repository settings.

## Pros and Cons of the Options

### Dependabot alerts with Gradle dependency submission, and Trivy for the WildFly server

* Good, because it uses the GitHub Advisory Database, which matches libraries by package name instead of by CPE.
* Good, because the dependency graph also feeds the `Dependency Review` gate in pull requests.
* Bad, because the Gradle dependencies only reach the dependency graph through the submission workflow.

### Snyk

* Good, because it suggests fixes.
* Bad, because its Gradle scan depends on a Docker image with a JDK that lags behind the JDK of ZAC.
* Bad, because the free plan runs on a personal token, and it does not scan the WildFly server.

### OWASP Dependency-Check and `npm audit`

* Good, because they run without an external account.
* Bad, because matching by CPE misses libraries and reports false positives, such as one Jetty vulnerability for
  each of ten Jetty libraries.
* Bad, because the NVD database needs its own workflow, a self-hosted runner and an API key.
* Bad, because they do not scan the WildFly server.

## More Information

* [ADR-0004](0004-use-trivy-for-docker-images-and-snyk-for-dependencies.md) chose Snyk for the dependencies;
  [ADR-0034](0034-scan-the-code-with-codeql-and-the-docker-images-and-helm-chart-with-trivy.md) superseded it and left
  dependency scanning to this ADR.
* [ADR-0006](0006-accept-outdated-jackson-in-flowable-until-flowable-8-1.md) accepts the outdated Jackson in
  Flowable 8.0.0; dismiss its Dependabot alerts as a tolerable risk, with a link to that ADR.
