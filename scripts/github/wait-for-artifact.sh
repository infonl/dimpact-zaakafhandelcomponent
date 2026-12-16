#!/usr/bin/env bash
#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#
# Waits until a job of this workflow run has uploaded an artifact. A job that only needs an artifact late can then start
# together with the job that builds it, and do its slow preparation, such as starting a kind stack, in the meantime.
# Fails when the job that uploads the artifact ends without it, when the REST API rate limit is used up, or after
# WAIT_FOR_ARTIFACT_TIMEOUT_SECONDS.
#
# Usage: wait-for-artifact.sh <artifact name> <name of the job that uploads it>
# Environment: GH_TOKEN (with 'actions: read'), GITHUB_REPOSITORY, GITHUB_RUN_ID, GITHUB_RUN_ATTEMPT
set -euo pipefail

artifact=$1
uploading_job=$2
# The GITHUB_TOKEN may send 1,000 requests to the REST API an hour per repository, or 15,000 on GitHub Enterprise
# Cloud, and all jobs of all runs share that limit. A conditional request that the API answers with
# 304 Not Modified does not count against it. Therefore the script sends the ETag of the previous answer with every
# check, so that it only pays for the first answer and for the answer that shows the artifact.
interval_seconds=${WAIT_FOR_ARTIFACT_INTERVAL_SECONDS:-15}
# The list of jobs changes with every step of every job, so the API almost never answers 304 to it, and every check
# of the uploading job counts against the limit. That check only finds a job that ended without the artifact.
job_check_interval_seconds=${WAIT_FOR_ARTIFACT_JOB_CHECK_INTERVAL_SECONDS:-120}
deadline=$((SECONDS + ${WAIT_FOR_ARTIFACT_TIMEOUT_SECONDS:-1800}))
# actions/download-artifact looks the artifact up by its ID. Just after the upload, that lookup can still miss an
# artifact which the lookup by name below already finds, and the download then fails with "No artifacts found for ID".
settle_seconds=${WAIT_FOR_ARTIFACT_SETTLE_SECONDS:-10}
max_consecutive_server_errors=3

response_file=$(mktemp)
error_file=$(mktemp)
trap 'rm -f "$response_file" "$error_file"' EXIT

counted_requests=0
not_modified_requests=0
consecutive_server_errors=0
artifacts_etag=""
jobs_etag=""

response_header() {
  sed -n '2,/^\r\{0,1\}$/p' "$response_file" | grep -i "^$1:" | head -n 1 | cut -d ' ' -f 2- | tr -d '\r' || true
}

# GETs a REST API path with the --jq filter, and with If-None-Match when an ETag is given.
# Sets status, etag and body. Exits when the API refuses the request.
api_get() {
  local path=$1 jq_filter=$2 if_none_match=$3
  local arguments=(api --include "$path" --jq "$jq_filter")
  if [ -n "$if_none_match" ]; then
    arguments+=(--header "If-None-Match: $if_none_match")
  fi
  # gh exits with 1 on every status from 300, also on 304 Not Modified, so the status line tells what happened
  gh "${arguments[@]}" >"$response_file" 2>"$error_file" || true
  status=$(head -n 1 "$response_file" | cut -d ' ' -f 2)
  etag=$(response_header etag)
  body=$(sed '1,/^\r\{0,1\}$/d' "$response_file")
  rate_limit=$(response_header x-ratelimit-limit)
  rate_limit_used=$(response_header x-ratelimit-used)

  if [ "$status" = 304 ]; then
    not_modified_requests=$((not_modified_requests + 1))
  else
    counted_requests=$((counted_requests + 1))
  fi

  case $status in
  200 | 304)
    consecutive_server_errors=0
    ;;
  403 | 429)
    if [ "$(response_header x-ratelimit-remaining)" = 0 ] || grep -qi 'rate limit' "$response_file" "$error_file"; then
      local reset seconds_to_reset
      reset=$(response_header x-ratelimit-reset)
      seconds_to_reset=$((${reset:-0} - $(date +%s)))
      echo "::error::The REST API rate limit of the GITHUB_TOKEN is used up (status $status, $rate_limit_used of" \
        "$rate_limit requests used, reset in ${seconds_to_reset}s), so this job cannot see when the artifact" \
        "'$artifact' is uploaded. Re-run the failed jobs after the reset." >&2
    else
      echo "::error::The REST API refused GET $path with status $status: $(cat "$error_file")" >&2
    fi
    exit 1
    ;;
  5* | "")
    consecutive_server_errors=$((consecutive_server_errors + 1))
    echo "GET $path failed with status ${status:-none}: $(cat "$error_file")" >&2
    if [ "$consecutive_server_errors" -ge "$max_consecutive_server_errors" ]; then
      echo "::error::GET $path failed $consecutive_server_errors times in a row" >&2
      exit 1
    fi
    ;;
  *)
    echo "::error::GET $path failed with status $status: $(cat "$error_file")" >&2
    exit 1
    ;;
  esac
}

artifact_uploaded() {
  api_get "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/artifacts?name=$artifact" '.total_count' \
    "$artifacts_etag"
  if [ "$status" != 200 ]; then
    return 1
  fi
  artifacts_etag=$etag
  [ "$body" -gt 0 ]
}

uploading_job_completed() {
  api_get "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/attempts/$GITHUB_RUN_ATTEMPT/jobs?per_page=100" \
    "[.jobs[] | select(.name == \"$uploading_job\") | .status] | first // \"not found\"" "$jobs_etag"
  if [ "$status" != 200 ]; then
    return 1
  fi
  jobs_etag=$etag
  [ "$body" = completed ]
}

echo "Waiting for the artifact '$artifact' of the job '$uploading_job'"
next_job_check=$((SECONDS + job_check_interval_seconds))
until artifact_uploaded; do
  if [ "$SECONDS" -ge "$next_job_check" ]; then
    next_job_check=$((SECONDS + job_check_interval_seconds))
    if uploading_job_completed; then
      # the job can upload the artifact just before it completes
      if artifact_uploaded; then
        break
      fi
      echo "::error::The job '$uploading_job' completed without uploading the artifact '$artifact'" >&2
      exit 1
    fi
  fi
  if [ "$SECONDS" -ge "$deadline" ]; then
    echo "::error::The artifact '$artifact' was not uploaded in time" >&2
    exit 1
  fi
  sleep "$interval_seconds"
done
sleep "$settle_seconds"
echo "The artifact '$artifact' is uploaded (after ${SECONDS}s)"
echo "REST API requests: $counted_requests counted against the rate limit, $not_modified_requests answered with" \
  "304 Not Modified, which do not count. The GITHUB_TOKEN has used $rate_limit_used of $rate_limit requests."
