---
status: superseded
superseded-by: 0040
date: 2026-12-16
decision-makers: Team Genève
tags: [security, ci, docker]
supersedes: 0004
---

# Scan the code with CodeQL and the Docker images and Helm chart with Trivy

## Context and Problem Statement

ADR 0004 scanned the published ZAC Docker image every weekday. Its results described `main` as it was at the last
scan, so a vulnerability that a merged pull request introduced, for example with a new base image, showed up in the
GitHub Security tab up to three days later. The third-party images that the Helm chart deploys, and the Python
scripts in the repository, were not scanned at all, and CodeQL was not part of any ADR. When and with which tools do
we scan the code, the Docker images and the Helm chart, so that the Security tab shows the state of `main`? See
[PZ-13811](https://dimpact.atlassian.net/browse/PZ-13811).

## Decision Drivers

* The GitHub Security tab shows the vulnerabilities of the current `main`, not of an older scan
* Vulnerabilities that become known without a change to ZAC are found within a day
* Every image that the Helm chart deploys is scanned, not only the ZAC image
* Free to use
* No scans that slow down every pull request without adding value

## Considered Options

* Scan after every change to `main` and every night
* Scan every weekday (ADR 0004)
* Scan the Docker images in every pull request

## Decision Outcome

Chosen option: "Scan after every change to `main` and every night", because it is the only option that keeps the
Security tab in line with `main` without slowing down pull requests.

* CodeQL scans the Java/Kotlin, JavaScript/TypeScript, GitHub Actions and Python code in every pull request, in the
  merge queue and after every push to `main`.
* Trivy scans the ZAC Docker image for critical and high vulnerabilities after `Build, test & deploy` pushes it from
  `main`, and the `latest` image every night.
* Trivy scans every third-party image in `charts/zac/values.yaml` for critical and high vulnerabilities when the
  values change on `main`, and every night. This includes the images of components that are disabled by default.
* Trivy scans the `Dockerfile` and the Helm chart for misconfigurations in every pull request and push to `main` that
  changes them, and every week.
* All results are uploaded to the GitHub Security tab, with a category per image.

This ADR does not decide how the dependencies of ZAC are scanned.

### Consequences

* Good, because the Security tab shows the vulnerabilities of the image that `main` produces, minutes after the push.
* Good, because new vulnerabilities in an unchanged image are found within a day, also at the weekend.
* Good, because the third-party images that ZAC deploys are scanned as well.
* Bad, because a vulnerability in an image is still found after the pull request that introduced it is merged.
* Bad, because the alerts of an image that is removed from the chart stay in the Security tab until its category is
  deleted there.

### Confirmation

The workflows `.github/workflows/codeql.yml`, `.github/workflows/trivy-docker-image-scan.yml` (called by the
`scan-docker-image` job of `.github/workflows/build-test-deploy.yml`), `.github/workflows/trivy-helm-chart-images-scan.yml`
and `.github/workflows/trivy-iac-scan.yml`.

## Pros and Cons of the Options

### Scan after every change to `main` and every night

* Good, because the results follow `main`.
* Bad, because it runs more scans than a weekday schedule.

### Scan every weekday (ADR 0004)

* Good, because it needs the fewest scans.
* Bad, because the results can be up to three days behind `main`.

### Scan the Docker images in every pull request

* Good, because a vulnerability is found before the pull request is merged.
* Bad, because every pull request waits for the image scan. ADR 0004 removed this scan from pull requests for that
  reason ([#4830](https://github.com/infonl/dimpact-zaakafhandelcomponent/pull/4830)).

## More Information

ADR 0004 also chose Snyk for the dependencies. That part is outside this ADR and is decided in a separate ADR.
