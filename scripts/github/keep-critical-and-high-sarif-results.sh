#!/usr/bin/env bash
#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#
# Keeps only the critical and high vulnerabilities in a SARIF file of Grype, in place, and prints them, because Grype
# has no option to limit its SARIF output by severity. GitHub code scanning ranks an alert by the 'security-severity'
# of its rule (9.0 or more critical, 7.0 or more high), so the same threshold keeps exactly the alerts that GitHub
# shows as critical or high.
#
# Usage: keep-critical-and-high-sarif-results.sh <SARIF file>
set -euo pipefail

sarif_file=$1
filtered_file=$(mktemp)

jq '.runs |= map(
      (.tool.driver.rules |= (. // [] | map(select((.properties["security-severity"] // "0" | tonumber) >= 7.0))))
      | ([.tool.driver.rules[].id]) as $rule_ids
      | .results |= (. // [] | map(select(.ruleId as $rule_id | $rule_ids | index($rule_id))))
    )' "$sarif_file" > "$filtered_file"
mv "$filtered_file" "$sarif_file"

jq -r '.runs[] | (.tool.driver.rules // [] | map({(.id): .properties["security-severity"]}) | add // {}) as $scores
  | .results[] | "\($scores[.ruleId])\t\(.ruleId)"' "$sarif_file" | sort -rn
echo "Critical and high vulnerabilities: $(jq '[.runs[].results[]] | length' "$sarif_file")"
