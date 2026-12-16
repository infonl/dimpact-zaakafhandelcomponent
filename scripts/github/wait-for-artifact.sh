#!/usr/bin/env bash
#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#
# Waits until a job of this workflow run has uploaded an artifact. A job that only needs an artifact late can then start
# together with the job that builds it, and do its slow preparation, such as starting a kind stack, in the meantime.
# Fails when the job that uploads the artifact ends without it, or after WAIT_FOR_ARTIFACT_TIMEOUT_SECONDS.
#
# Usage: wait-for-artifact.sh <artifact name> <name of the job that uploads it>
# Environment: GH_TOKEN (with 'actions: read'), GITHUB_REPOSITORY, GITHUB_RUN_ID, GITHUB_RUN_ATTEMPT
set -euo pipefail

artifact=$1
uploading_job=$2
# Every check is a request to the REST API, which allows the GITHUB_TOKEN 1000 requests an hour per repository.
interval_seconds=${WAIT_FOR_ARTIFACT_INTERVAL_SECONDS:-15}
deadline=$((SECONDS + ${WAIT_FOR_ARTIFACT_TIMEOUT_SECONDS:-1800}))
# actions/download-artifact looks the artifact up by its ID. Just after the upload, that lookup can still miss an
# artifact which the lookup by name below already finds, and the download then fails with "No artifacts found for ID".
settle_seconds=${WAIT_FOR_ARTIFACT_SETTLE_SECONDS:-10}

artifact_uploaded() {
  [ "$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/artifacts?name=$artifact" --jq '.total_count')" -gt 0 ]
}

uploading_job_status() {
  gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/attempts/$GITHUB_RUN_ATTEMPT/jobs?per_page=100" \
    --jq "[.jobs[] | select(.name == \"$uploading_job\") | .status] | first // \"not found\""
}

echo "Waiting for the artifact '$artifact' of the job '$uploading_job'"
checks=0
until artifact_uploaded; do
  checks=$((checks + 1))
  # the job status costs another request, so check it every fourth time only
  if [ $((checks % 4)) -eq 0 ] && [ "$(uploading_job_status)" = completed ]; then
    # the job can upload the artifact just before it completes
    if artifact_uploaded; then
      break
    fi
    echo "The job '$uploading_job' completed without uploading the artifact '$artifact'" >&2
    exit 1
  fi
  if [ "$SECONDS" -ge "$deadline" ]; then
    echo "The artifact '$artifact' was not uploaded in time" >&2
    exit 1
  fi
  sleep "$interval_seconds"
done
sleep "$settle_seconds"
echo "The artifact '$artifact' is uploaded (after ${SECONDS}s)"
