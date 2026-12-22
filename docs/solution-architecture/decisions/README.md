# Architecture Decision Records

This directory contains the Architecture Decision Records (ADRs) of ZAC, in the [MADR 4](https://adr.github.io/madr/)
format. An ADR records one architecturally significant decision: its context, the options considered, the outcome
and its consequences. See [ADR-0007](0007-record-architecture-decisions-in-git-as-madr.md) for why we use them.

## Index

| ADR                                                                      | Title                                                                    | Status   | Summary                                                                                                |
|--------------------------------------------------------------------------|--------------------------------------------------------------------------|----------|--------------------------------------------------------------------------------------------------------|
| [0001](0001-use-mermaid-for-diagrams-as-code.md)                         | Use Mermaid as diagrams-as-code tool in our technical documentation      | accepted | Diagrams in the technical documentation are Mermaid code in Markdown.                                  |
| [0002](0002-automate-release-notes-and-versioning.md)                    | Automate release notes and versioning                                    | accepted | Releases are started by hand with a choice of version bump; tags and release notes are automated.      |
| [0003](0003-validate-fields-in-frontend-and-in-backend-only-when-needed.md) | Always validate fields in the frontend and in the backend only when needed | accepted | The frontend validates all fields; the backend only when it adds value against attacks.                |
| [0004](0004-use-trivy-for-docker-images-and-snyk-for-dependencies.md) | Use Trivy for Docker image scanning and Snyk for dependency scanning | superseded | Trivy scans the published Docker image every weekday; Snyk scans the dependencies every week.           |
| [0005](0005-use-renovate-for-dependency-updates.md)                      | Use Renovate for automated dependency updates                            | accepted | Renovate replaces Dependabot for all dependency updates.                                               |
| [0006](0006-accept-outdated-jackson-in-flowable-until-flowable-8-1.md)   | Accept the outdated Jackson component in Flowable until Flowable 8.1     | accepted | The Jackson warnings in Flowable 8.0.0 are an accepted risk until Flowable 8.1.                        |
| [0007](0007-record-architecture-decisions-in-git-as-madr.md)             | Record architecture decisions in Git as MADR                             | accepted | Architecture decisions are MADR files in `docs/solution-architecture/decisions`, reviewed in pull requests.                        |
| [0008](0008-update-the-ui-without-waiting-for-notifications-on-zac-initiated-changes.md) | Update the UI without waiting for notifications on changes that ZAC initiates | accepted | ZAC sends screen events as soon as an external system confirms a change that ZAC initiated.            |
| [0009](0009-use-jol-to-measure-the-memory-usage-of-the-ztc-caches.md)    | Use JOL to measure the memory usage of the ZTC caches                    | accepted | JOL measures the ZTC caches on the admin page; its use of `sun.misc.Unsafe` is an accepted risk.       |
| [0010](0010-cache-read-only-data-in-a-request-scoped-bean.md)            | Cache data that a request only reads in a request-scoped bean            | accepted | A `@RequestScoped` bean may cache data that a request reads but does not change, inside HTTP requests. |
| [0011](0011-mask-personal-data-in-a-wildfly-logging-filter.md) | Mask personal data in all backend logging with a WildFly logging filter | superseded | A WildFly logging filter masks BSNs and IBANs in every log record, whatever its log level or logger. |
| [0012](0012-use-helm-unittest-for-unit-tests-of-the-helm-chart.md) | Use helm-unittest for unit tests of the Helm chart | accepted | CI tests the rendered templates of the Helm chart with helm-unittest, without a cluster. |
| [0013](0013-publish-the-helm-chart-on-gh-pages-without-github-releases.md) | Publish the Helm chart on gh-pages without GitHub releases | proposed | The chart packages are on the `gh-pages` branch; publishing the chart creates a tag but no release. |
| [0014](0014-keep-only-release-tags-and-releases.md) | Keep only release tags and releases | proposed | Only sprint, hotfix and deployed releases, plus the chart tags, are kept; a weekly check enforces it. |
| [0015](0015-use-europe-amsterdam-and-half-open-date-ranges.md) | Use Europe/Amsterdam and half-open date ranges | accepted | ZAC uses `Europe/Amsterdam`; a date range includes its whole end date; date and time handling lives in one module per side. |
| [0016](0016-clear-an-application-wide-cache-at-once-and-after-the-transaction-completes.md) | Clear an application-wide cache at once and again after the transaction that changes its data completes | accepted | A change clears the cache at once, and an `AFTER_COMPLETION` observer of a CDI event clears it again after a commit or rollback. |
| [0017](0017-use-playwright-bdd-as-the-only-runner-of-the-end-to-end-tests.md) | Use playwright-bdd as the only runner of the end-to-end tests | accepted | playwright-bdd replaces cucumber-js; a legacy feature is deleted when its scenarios are replaced. |
| [0018](0018-select-the-target-of-the-end-to-end-tests-with-a-checked-in-profile.md) | Select the target of the end-to-end tests with a checked-in profile | accepted | `E2E_TARGET` selects a profile without secrets; the kind stack needs no configuration. |
| [0019](0019-read-a-paged-list-with-get-and-query-parameters.md) | Read a paged list with GET and query parameters | proposed | A paged list is read with `GET` and the query parameters `page`, `rows`, `sortField`, `sortOrder` and the filters, answered with a `RestResultaat`. |
| [0020](0020-declare-what-each-write-invalidates-in-one-exhaustive-map.md) | Declare what each write invalidates in one exhaustive map | accepted | `INVALIDATION_MAP` has a rule for every write in the OpenAPI spec, which `ZacQueryClient` applies as the last `onSuccess` step. |
| [0021](0021-log-only-typed-log-events-through-zaclogger.md) | Log only typed log events through ZacLogger | accepted | All backend logging goes through `ZacLogger` as typed `LogEvent`s, with fields as MDC entries, `@Redacted` masking and employees as Keycloak user IDs. |
| [0022](0022-mask-personal-data-in-log-records-and-their-fields-with-a-wildfly-logging-filter.md) | Mask personal data in log records and their fields with a WildFly logging filter | accepted | A WildFly logging filter masks BSNs and IBANs in the message, exceptions and MDC fields of every log record. |
| [0023](0023-send-every-screen-event-to-the-connections-that-may-read-it.md) | Send every screen event to the connections that may read it | accepted | ZAC sends each screen event, without subscriptions, to the connections whose user may read the resource, and not to the tab that made the change; one exhaustive `SCREEN_EVENT_MAP` turns it into cache invalidation. |
| [0024](0024-let-a-client-that-may-have-missed-a-screen-event-read-everything-again.md) | Let a client that may have missed a screen event read everything again | accepted | When ZAC cannot determine who may read an event, it retries and then closes the connections; after every reconnect, and when the heartbeat stops, the client reads its visible data again. |
| [0025](0025-check-the-conventions-of-log-events-with-zac-detekt-rules.md) | Check the conventions of log events with ZAC Detekt rules | proposed | ZAC Detekt rules with type information report a description of a log event that is not fixed text and a field that is no standard field name of `LogFieldNames`. |
| [0026](0026-allow-free-text-debug-logging-on-a-developers-machine-only.md) | Allow free-text debug logging on a developer's machine only | proposed | `ZacLogger.debug(message)` logs free text at `FINE` for local debugging; detekt fails on every call, so it never reaches a ZAC environment. |
| [0027](0027-use-the-tanstack-query-api-directly-and-handle-every-write-in-the-mutation-cache.md) | Use the TanStack Query API directly and handle every write in the mutation cache | superseded | Components and services use the TanStack Query API without project helpers; the `MutationCache` opens the error dialog and applies the rule of `INVALIDATION_MAP` for every write. |
| [0028](0028-answer-a-gap-in-the-functional-setup-of-a-zaaktype-with-409.md) | Answer a gap in the functional setup of a zaaktype with 409 | accepted | A failure that a functioneel beheerder can fix in the setup of a zaaktype is a `ZacSetupException`, answered 409 at `WARNING`; deployment and integration misconfiguration stays 500 at `SEVERE`. |
| [0029](0029-run-only-the-bpmn-elements-delegates-and-expressions-that-zac-supports.md) | Run only the BPMN elements, delegates and expressions that ZAC supports | proposed | An allowlist of BPMN elements, ZAC delegates and expression members, checked at upload; the expression rules also apply in the Flowable process engine. |
| [0030](0030-log-one-record-per-unit-of-work-with-the-fields-of-its-log-events.md) | Log one record per unit of work with the fields of its log events | proposed | `ZacLogger.withUnitOfWork` writes one `UnitOfWorkCompleted` record per unit of work instead of a record per log event, with an object per event that `ZacJsonFormatter` writes. |
| [0031](0031-store-a-received-notification-before-handling-it-and-retry-each-handler-on-its-own.md) | Store a received notification before handling it, and retry each handler on its own | proposed | The notification endpoint stores each notification in the ZAC database and answers `204`; a worker runs the handlers, keeps a status per handler and retries only a failed handler. |
| [0032](0032-check-the-licenses-of-dependencies-in-pull-requests-and-report-them-every-week.md) | Check the licenses of dependencies in pull requests and report them every week | proposed | The `License Check` workflow checks the declared licenses in CycloneDX SBOMs against `.github/license-policy.yml` on pull requests that change dependencies and every week. |
| [0033](0033-attest-the-build-provenance-and-sboms-of-the-published-docker-image.md) | Attest the build provenance and SBOMs of the published Docker image | superseded | Every image pushed from `main` or a hotfix branch gets a signed build provenance and three CycloneDX SBOM attestations; the SBOMs are attached to the release. |
| [0034](0034-scan-the-code-with-codeql-and-the-docker-images-and-helm-chart-with-trivy.md) | Scan the code with CodeQL and the Docker images and Helm chart with Trivy | superseded | CodeQL scans every pull request and push to `main`; Trivy scans the ZAC image and the Helm chart images after every change to `main` and every night, and the Dockerfile and chart for misconfigurations. |
| [0035](0035-use-dependabot-alerts-for-dependencies-and-trivy-for-the-wildfly-server.md) | Use Dependabot alerts for the dependencies and Trivy for the WildFly server | accepted | Dependabot alerts, fed by the Gradle dependency submission, report the vulnerabilities of the dependencies; Trivy scans the libraries of the WildFly server in the bootable JAR. |
| [0036](0036-attest-the-build-provenance-and-sboms-of-the-docker-image-including-the-wildfly-server.md) | Attest the build provenance and SBOMs of the Docker image, including the WildFly server | accepted | Every image pushed from `main` or a hotfix branch gets a signed build provenance and four CycloneDX SBOM attestations, including the WildFly server; the SBOMs are attached to the release. |
| [0037](0037-keep-the-zookeeper-image-of-the-zookeeper-operator-until-the-operator-is-replaced.md) | Keep the ZooKeeper image of the zookeeper-operator until the operator is replaced | accepted | The hooks of the zookeeper-operator run a maintained kubectl image; ZooKeeper keeps the pravega image, because the Adobe image needs the Adobe operator. |
| [0038](0038-hide-an-unfinished-feature-behind-a-deployment-time-feature-flag.md) | Hide an unfinished feature behind a deployment-time feature flag | accepted | An unfinished feature is hidden behind an environment variable `FEATURE_FLAG_<NAME>` (default `false`), set from the Helm value `featureFlags.<name>` and read by the frontend from `/rest/configuratie/feature-flags/<name>`; the pull request that finishes the feature removes the flag. |
| [0039](0039-set-the-http-security-headers-in-wildfly.md) | Set the HTTP security headers in WildFly | accepted | Undertow response-header filters add the security headers to every response of ZAC; the Helm chart nginx no longer sets them; an installation can replace only the Content-Security-Policy. |
| [0040](0040-scan-the-code-with-codeql-the-docker-images-with-grype-and-the-infrastructure-code-with-trivy.md) | Scan the code with CodeQL, the Docker images with Grype and the infrastructure code with Trivy | accepted | Grype scans the ZAC image and the chart images after a change on `main` and every night, reporting critical and high vulnerabilities, also without a fix; Trivy scans the Dockerfile and the Helm chart for misconfigurations. |
| [0041](0041-declare-an-application-wide-frontend-service-with-service.md) | Declare an application-wide frontend service with @Service() | accepted | A frontend service with one instance for the whole application uses `@Service()`; a service that a component or route provides keeps `@Injectable()`; the ESLint rule `@angular-eslint/prefer-service-decorator` enforces it. |
| [0042](0042-use-the-tanstack-query-api-of-the-stable-angular-adapter-directly-and-handle-every-write-in-the-mutation-cache.md) | Use the TanStack Query API of the stable Angular adapter directly and handle every write in the mutation cache | accepted | Components and services use the TanStack Query API of `@tanstack/angular-query` without project helpers; the `MutationCache` opens the error dialog and applies the rule of `INVALIDATION_MAP` for every write. |

## When to write an ADR

Write an ADR for a decision that is hard to reverse or that affects more than one part of ZAC. For example:

* a new framework, library or external service, or replacing one
* a new architectural layer, pattern or integration style
* a cross-cutting convention, such as how we validate, log, authorise or version
* an accepted risk, such as a known vulnerability we do not fix yet

Do not write an ADR for a decision that only affects one feature. Use an [OpenSpec](../../../openspec) change for that.

## How to write an ADR

1. Copy [the template](template.md) to `NNNN-short-title.md`, where `NNNN` is the next free number.
2. Fill in the front matter and the sections. Remove the optional sections you do not need: Decision Drivers,
   Confirmation, Pros and Cons of the Options and More Information.
3. Add a row to the index above.
4. Add the ADR to the pull request that implements the decision, or to a pull request of its own when the decision
   is taken before its implementation starts. Set the status to `accepted`, so that merging the pull request accepts
   the decision. Use `proposed` only to merge a decision that is not yet taken.

## Statuses

| Status       | Meaning                                                                           |
|--------------|-----------------------------------------------------------------------------------|
| `proposed`   | The decision is under discussion and is not binding yet.                          |
| `accepted`   | The decision is binding.                                                          |
| `rejected`   | The decision was considered and rejected.                                         |
| `deprecated` | The decision no longer applies, and no other decision replaces it.                |
| `superseded` | A newer ADR replaces the decision. The `superseded-by` front matter names it.     |

## Changing a decision

The body of an accepted ADR is never changed. To change a decision, write a new ADR with `supersedes: NNNN` in its
front matter, and change only the front matter of the old ADR: set `status: superseded` and `superseded-by: NNNN`.
To end a decision without a replacement, set its status to `deprecated`.

The `Check ADRs` workflow enforces these rules. Run it locally with:

```shell
python3 scripts/adr/check-adrs.py --base origin/main
```
