---
status: accepted
date: 2026-12-18
decision-makers: Team Genève
tags: [security, ci, docker]
supersedes: 0034
---

# Scan the code with CodeQL, the Docker images with Grype and the infrastructure code with Trivy

## Context and Problem Statement

ADR 0034 scans the Docker images with Trivy. Trivy reports no vulnerabilities at all in the ZAC Docker image, because
it cannot match the packages of RHEL 10: it finds the advisories of a Red Hat package through the Red Hat repositories
that the image lists in its build information, and falls back to a default list per RHEL version when the image has
none. The `eclipse-temurin` UBI 10 image that ZAC builds on has no build information, and the default list ends at
RHEL 9 ([aquasecurity/trivy#11172](https://github.com/aquasecurity/trivy/issues/11172), closed without a fix). On the
same image, Grype reports 384 vulnerabilities in its 152 RHEL packages, 15 of them high. Trivy also misses programs
outside a package manager, such as the BusyBox binary of the `busybox` image and a JDK in the `zookeeper` image.
Which tool scans the Docker images, so that the GitHub Security tab shows their vulnerabilities? See
[PZ-13830](https://dimpact.atlassian.net/browse/PZ-13830).

## Decision Drivers

* Every package in every image that ZAC ships or deploys is checked, whatever its base image
* The GitHub Security tab shows the vulnerabilities of the current `main`, not of an older scan
* Vulnerabilities that become known without a change to ZAC are found within a day
* Free to use
* No scans that slow down every pull request without adding value

## Considered Options

* Grype for the Docker images, Trivy for the infrastructure code
* Trivy for the Docker images and the infrastructure code (ADR 0034)
* Grype and Trivy both for the Docker images

## Decision Outcome

Chosen option: "Grype for the Docker images, Trivy for the infrastructure code", because Grype is the only one of the
two that matches the packages of RHEL 10, and it also finds programs outside a package manager.

* CodeQL scans the Java/Kotlin, JavaScript/TypeScript, GitHub Actions and Python code in every pull request, in the
  merge queue and after every push to `main`.
* Grype scans the ZAC Docker image after `Build, test & deploy` pushes it from `main`, and the `latest` image every
  night.
* Grype scans every third-party image in `charts/zac/values.yaml` when the values change on `main`, and every night.
  This includes the images of components that are disabled by default.
* The image scans report every critical and high vulnerability, also when no fix exists yet. Grype has no option to
  limit its SARIF output, so `scripts/github/keep-critical-and-high-sarif-results.sh` keeps the vulnerabilities with
  a `security-severity` of 7.0 or more, the threshold at which GitHub shows an alert as high.
* Trivy scans the `Dockerfile` and the Helm chart for misconfigurations in every pull request and push to `main` that
  changes them, and every week. Grype has no misconfiguration scanner.
* All results are uploaded to the GitHub Security tab, with a category per image.

This ADR does not decide how the dependencies of ZAC and the WildFly server inside the ZAC image are scanned: see ADR
0035.

### Consequences

* Good, because the vulnerabilities of the RHEL packages in the ZAC image are reported.
* Good, because the Security tab shows the vulnerabilities of the image that `main` produces, minutes after the push,
  and new vulnerabilities in an unchanged image within a day.
* Neutral, because for Debian packages without a Debian severity Grype uses the CVSS score, where Trivy reports the
  severity that Debian gives, which is often lower. More Debian vulnerabilities are shown as high.
* Bad, because a vulnerability in an image is still found after the pull request that introduced it is merged.
* Bad, because the alerts of an image that is removed from the chart, or whose name changes, stay in the Security tab
  until its category is deleted there.
* Bad, because two scanners have to be kept up to date instead of one.

### Confirmation

The workflows `.github/workflows/codeql.yml`, `.github/workflows/grype-docker-image-scan.yml` (called by the
`scan-docker-image` job of `.github/workflows/build-test-deploy.yml`), `.github/workflows/grype-helm-chart-images-scan.yml`
and `.github/workflows/trivy-iac-scan.yml`.

## Pros and Cons of the Options

### Grype for the Docker images, Trivy for the infrastructure code

* Good, because Grype matches the packages of RHEL 10 and finds binaries such as a JDK or BusyBox.
* Bad, because Grype names some Java libraries with another group ID than Maven does, so it can miss their
  advisories: in the WildFly server it misses two medium vulnerabilities of `opentelemetry-api` that Trivy finds.
  The WildFly server stays with Trivy (ADR 0035).

### Trivy for the Docker images and the infrastructure code (ADR 0034)

* Good, because one tool covers everything.
* Bad, because it reports nothing for the RHEL 10 packages of the ZAC image, without a warning.

### Grype and Trivy both for the Docker images

* Good, because each finds some vulnerabilities that the other misses, such as unfixed vulnerabilities of Debian 11
  that Grype no longer reports.
* Bad, because most vulnerabilities would appear twice in the Security tab, under different rules.

## More Information

* [Grype](https://github.com/anchore/grype)
* ADR 0034 decided when the images are scanned; this ADR keeps those moments and changes the tool.
