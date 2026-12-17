[//]: # (SPDX-FileCopyrightText: 2023 INFO.nl
[//]: # (SPDX-License-Identifier: EUPL-1.2+)

# Testing GitHub Actions using ACT

GitHub Actions can be tested using the [ACT](https://github.com/nektos/act)
testing framework. Please refer it's documentation for details.

## Setup
To be able to run ACT, it needs to be installed. The following command can be
used to install it using HomeBrew:
```shell
brew install act
```

## Configuration
The act runner reads the local configuration from the [`.actrc`](.actrc) file in
this directory.

## Environment
The environment variables required by the GitHub workflow should be provided in an
`.env` file in this directory.

## Secrets
Secrets are by default loaded from the [`.secrets`](.secrets) file in this
directory. This file will NOT be committed into the repository to
ensure no secrets will accidentally be exposed there.

## Script
There's a script that kicks off act in the correct location:
```shell
./test-workflows.sh
```

This script can be used to test the whole flow, or you can adjust it so that it
only runs a single job.

# Clean up tags and releases

[`cleanup-tags-and-releases.py`](cleanup-tags-and-releases.py) applies the retention policy of
[ADR-0014](../../docs/solution-architecture/decisions/0014-keep-only-release-tags-and-releases.md) to the Git tags and
GitHub releases. Without arguments it changes nothing and writes `keep.txt` and `delete.txt`:

```shell
python3 scripts/github/cleanup-tags-and-releases.py                    # dry run, without the chart releases
python3 scripts/github/cleanup-tags-and-releases.py --include-charts   # dry run, with the chart releases
python3 scripts/github/cleanup-tags-and-releases.py --check            # exit 1 when something is outside the policy
```

Delete with the workflow `Clean up tags and releases` (mode `apply`) rather than locally. The GitHub rate limit makes
the first cleanup take several hours; the workflow stops before the job time limit, and a new run continues.
The chart tags `zaakafhandelcomponent-*` are always kept; `include-charts` only deletes their releases. Only select
`include-charts` after the workflow `Helm chart release` ran with `migrate-chart-packages`, see
[ADR-0013](../../docs/solution-architecture/decisions/0013-publish-the-helm-chart-on-gh-pages-without-github-releases.md).

# Clean up superseded caches

[`clean-up-superseded-caches.py`](clean-up-superseded-caches.py) deletes the GitHub Actions cache entries that a newer
entry of the same family has replaced: Trivy databases, CodeQL overlay databases, Jest transform caches and Gradle
dependency and transform entries. The docstring of the script lists what it keeps. The workflow
`Clean up superseded caches` runs it every hour. Without arguments it changes nothing and lists what it would delete:

```shell
python3 scripts/github/clean-up-superseded-caches.py           # dry run
python3 scripts/github/clean-up-superseded-caches.py --apply   # delete
```

# License report

[`license-report.py`](license-report.py) checks the licenses in CycloneDX SBOMs against the license policy in
[`.github/license-policy.yml`](../../.github/license-policy.yml) and writes a Markdown report.
The `License Check` workflow runs it on pull requests that change dependencies, in the merge queue and every
week, and fails on a dependency that needs review; see ADR 0032. To run it locally:
```shell
./gradlew cyclonedxDirectBom
yq --output-format=json .github/license-policy.yml > policy.json
python3 scripts/github/license-report.py --policy policy.json \
  --sbom "Backend (Gradle)=build/reports/cyclonedx-direct/bom.json" --output license-report.md
```
