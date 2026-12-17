#!/usr/bin/env bash
#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#
# Tests the upgrade of the Solr that the ZAC Helm chart deploys through the Solr operator, from one version of the
# chart to another, in an empty kind cluster:
#
#   1. installs the Solr operator CRDs and the chart before the change, with the CRD procedure of the chart README
#   2. creates the 'zac' collection with the command of the init container of the chart, adds a schema field and
#      indexes documents
#   3. replaces the CRDs and upgrades to the chart after the change
#   4. checks that every Solr node runs the new Solr version and is ready, that every ZooKeeper node runs the
#      ZooKeeper image of the chart and is ready, that the collection is healthy and still holds the documents and the
#      schema field in every replica, that ZAC can still ping, index and search, and that the liveness probe of the
#      chart succeeds on every node
#
# The two charts may be the same, to test an install without an upgrade.
#
# Requires bash 4 or newer, kubectl with the kind cluster as its current context, helm, yq (mikefarah) and jq. Run
# `helm dependency build` on both charts first.

set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "Usage: $0 <chart before the change> <chart after the change>" >&2
  exit 1
fi

chart_before="$1"
chart_after="$2"
test_values="$(cd "$(dirname "$0")" && pwd)/solr-operator-upgrade-test-values.yaml"

# The values of the chart make the operator watch the 'default' namespace only.
namespace=default
release=zac
solrcloud=zac-solr
# The ZooKeeper pods of the SolrCloud carry the solr-cloud label too, so the selector also needs the technology label.
solr_pod_selector="solr-cloud=$solrcloud,technology=solr-cloud"
solr_url="http://$solrcloud-solrcloud-common/solr"
document_count=10
timeout_seconds=1200

# The script replaces cluster-wide CRDs and changes the namespace of the current context, so it only runs on kind.
current_context="$(kubectl config current-context)"
if [[ "$current_context" != kind-* ]]; then
  echo "ERROR: the current kubectl context '$current_context' is not a kind cluster" >&2
  exit 1
fi
kubectl config set-context --current --namespace "$namespace" > /dev/null

log() {
  echo "==> $*"
}

fail() {
  echo "ERROR: $*" >&2
  exit 1
}

print_diagnostics() {
  echo "::group::Diagnostics"
  kubectl get solrcloud,zookeepercluster,pods -o wide || true
  kubectl describe solrcloud "$solrcloud" || true
  kubectl describe zookeepercluster || true
  echo "--- deployment/solr-operator"
  kubectl logs deployment/solr-operator --tail 300 || true
  echo "--- deployment/zookeeper-operator"
  kubectl logs deployment/zookeeper-operator --tail 150 || true
  local pod
  for pod in $(kubectl get pods -o name 2> /dev/null); do
    [[ "$pod" == pod/"$solrcloud"-* ]] || continue
    echo "--- $pod"
    kubectl describe "$pod" | sed -n '/^Containers:/,/^Conditions:/p;/^Events:/,$p' || true
    echo "--- $pod: logs"
    kubectl logs "$pod" --all-containers --tail 150 || true
    echo "--- $pod: logs of the previous container"
    kubectl logs "$pod" --all-containers --previous --tail 150 2> /dev/null || true
  done
  kubectl get events --sort-by .lastTimestamp | tail -50 || true
  echo "::endgroup::"
}
trap 'exit_status=$?; if ((exit_status != 0)); then print_diagnostics; fi' EXIT

# Prints the Helm arguments for the values of the given chart, one per line.
chart_values() {
  printf '%s\n' --values "$1/ci/zac-chart-test-values.yaml" --values "$test_values"
}

solr_operator_version() {
  yq '.dependencies[] | select(.name == "solr-operator") | .version' "$1/Chart.yaml"
}

solr_image_tag() {
  yq '.["solr-operator"].solr.image.tag' "$1/values.yaml"
}

zookeeper_image_tag() {
  yq '.["solr-operator"]["zookeeper-operator"].zookeeper.image.tag' "$1/values.yaml"
}

solr_crds_url() {
  echo "https://solr.apache.org/operator/downloads/crds/v$(solr_operator_version "$1")/all-with-dependencies.yaml"
}

init_solr_zac_core_command() {
  local chart="$1" values
  mapfile -t values < <(chart_values "$chart")
  helm template "$release" "$chart" "${values[@]}" 2> /dev/null \
    | yq 'select(.kind == "Deployment" and .metadata.name == "'"$release"'")
      | .spec.template.spec.initContainers[] | select(.name == "init-solr-zac-core") | .command[2]'
}

wait_until() {
  local description="$1"
  shift
  local deadline=$((SECONDS + timeout_seconds)) attempt=0
  until "$@"; do
    ((SECONDS < deadline)) || fail "timed out after ${timeout_seconds}s waiting for $description"
    if ((++attempt % 6 == 0)); then
      log "still waiting for $description"
      kubectl get solrcloud,zookeepercluster,pods -o wide || true
    fi
    sleep 10
  done
}

solr_nodes_run() {
  local image_tag="$1"
  local replicas
  replicas="$(kubectl get solrcloud "$solrcloud" -o jsonpath='{.spec.replicas}' 2> /dev/null)" || return 1
  kubectl get pods -l "$solr_pod_selector" -o json | jq -e --arg tag "$image_tag" --argjson replicas "${replicas:-0}" '
    [.items[] | select(.metadata.deletionTimestamp == null)] as $pods
    | ($pods | length) == $replicas
    and all($pods[];
      (.spec.containers[] | select(.name == "solrcloud-node") | .image | endswith($tag))
      and any(.status.conditions[]?; .type == "Ready" and .status == "True"))' > /dev/null \
    && solr_pods_on_update_revision
}

# A change that keeps the image tag, such as one to a probe, would otherwise be checked on the old pods.
solr_pods_on_update_revision() {
  local update_revision
  update_revision="$(kubectl get statefulset "$solrcloud-solrcloud" -o json 2> /dev/null \
    | jq -er 'select(.status.observedGeneration == .metadata.generation) | .status.updateRevision')" || return 1
  kubectl get pods -l "$solr_pod_selector" -o json | jq -e --arg revision "$update_revision" '
    all(.items[] | select(.metadata.deletionTimestamp == null);
      .metadata.labels["controller-revision-hash"] == $revision)' > /dev/null
}

zookeeper_nodes_run() {
  local image_tag="$1"
  local replicas
  replicas="$(kubectl get zookeepercluster "$solrcloud-solrcloud-zookeeper" -o jsonpath='{.spec.replicas}' 2> /dev/null)" \
    || return 1
  kubectl get pods -l "app=$solrcloud-solrcloud-zookeeper" -o json | jq -e --arg tag "$image_tag" \
    --argjson replicas "${replicas:-0}" '
    [.items[] | select(.metadata.deletionTimestamp == null)] as $pods
    | ($pods | length) == $replicas
    and all($pods[];
      (.spec.containers[0].image | endswith($tag))
      and any(.status.conditions[]?; .type == "Ready" and .status == "True"))' > /dev/null
}

generation_of() {
  kubectl get "$1" -o jsonpath='{.metadata.generation}' 2> /dev/null
}

# Helm does not wait for the operator, so after a change to the SolrCloud or to the operator version this waits until
# the operator has passed it on to the StatefulSet of Solr. A change that does not touch that StatefulSet, such as one
# to ZooKeeper, waits a minute.
wait_for_operator_reconcile() {
  local solrcloud_generation_before="$1" statefulset_generation_before="$2" deadline=$((SECONDS + 60))
  [[ "$(generation_of "solrcloud/$solrcloud")" != "$solrcloud_generation_before" \
    || "$(solr_operator_version "$chart_before")" != "$(solr_operator_version "$chart_after")" ]] || return 0
  until [[ "$(generation_of "statefulset/$solrcloud-solrcloud")" != "$statefulset_generation_before" ]]; do
    ((SECONDS < deadline)) || return 0
    sleep 5
  done
}

# Runs curl in the client pod, as the Solr admin account that ZAC uses.
solr_request() {
  # shellcheck disable=SC2016 # the credentials expand in the client pod, so they stay out of the logs
  kubectl exec solr-client -- sh -c 'curl -sS -f -u "$SOLR_USERNAME:$SOLR_PASSWORD" "$@"' curl "$@"
}

collection_is_healthy() {
  [[ "$(solr_request "$solr_url/admin/collections?action=CLUSTERSTATUS&collection=zac" 2> /dev/null \
    | jq -r '.cluster.collections.zac.health')" == GREEN ]]
}

document_count_on() {
  solr_request "$1/zac/select?q=*:*&rows=0" | jq -r '.response.numFound'
}

expect() {
  local description="$1" expected="$2" actual="$3"
  [[ "$actual" == "$expected" ]] || fail "$description: expected '$expected', got '$actual'"
  log "$description: $actual"
}

start_solr_client() {
  kubectl delete pod solr-client --ignore-not-found --wait > /dev/null
  kubectl apply -f - << EOF
apiVersion: v1
kind: Pod
metadata:
  name: solr-client
spec:
  restartPolicy: Never
  containers:
    - name: curl
      image: $(yq '.global.curlImage.repository + ":" + .global.curlImage.tag' "$chart_after/values.yaml")
      command: ["sleep", "infinity"]
      env:
        - name: SOLR_USERNAME
          value: admin
        - name: SOLR_PASSWORD
          valueFrom:
            secretKeyRef:
              name: $solrcloud-solrcloud-security-bootstrap
              key: admin
EOF
  kubectl wait pod/solr-client --for condition=Ready --timeout 300s > /dev/null
}

create_zac_collection() {
  local command
  command="$(init_solr_zac_core_command "$1")"
  [[ -n "$command" ]] || fail "the chart has no init-solr-zac-core init container"
  local attempt
  for attempt in 1 2 3 4 5 6; do
    kubectl exec solr-client -- sh -c "$command" > /dev/null && return 0
    log "the init container command failed (attempt $attempt), retrying"
    sleep 10
  done
  fail "the init container command of the chart did not create the zac collection"
}

check_solr() {
  local image_tag="$1" expected_document_count="$2"
  local solr_version="${image_tag%%[-@]*}"

  expect "Solr version" "$solr_version" \
    "$(solr_request "$solr_url/admin/info/system?wt=json" | jq -r '[.. | ."solr-spec-version"? // empty][0]')"
  wait_until "a healthy zac collection" collection_is_healthy
  expect "ping of the zac collection" OK "$(solr_request "$solr_url/zac/admin/ping" | jq -r '.status')"
  expect "schema field" upgrade_test \
    "$(solr_request "$solr_url/zac/schema/fields/upgrade_test" | jq -r '.field.name')"
  expect "documents through the Solr service" "$expected_document_count" "$(document_count_on "$solr_url")"

  check_replicas "$expected_document_count"

  local pod
  for pod in $(kubectl get pods -l "$solr_pod_selector" -o jsonpath='{.items[*].metadata.name}'); do
    local probe_command
    mapfile -t probe_command < <(kubectl get pod "$pod" -o json \
      | jq -r '.spec.containers[] | select(.name == "solrcloud-node") | .livenessProbe.exec.command[]')
    ((${#probe_command[@]} > 0)) || fail "the solrcloud-node container of $pod has no exec liveness probe"
    kubectl exec "$pod" -c solrcloud-node -- "${probe_command[@]}" || fail "the liveness probe fails on $pod"
    log "liveness probe on node $pod: OK"
  done

  if [[ -n "$(kubectl get events -o name --field-selector \
    "involvedObject.kind=SolrCloud,involvedObject.name=$solrcloud,reason=UnsupportedSolrVersion")" ]]; then
    fail "the Solr operator does not support Solr $image_tag"
  fi
}

# Counts the documents in every replica core on its own (distrib=false), because a query through a node is distributed
# and so also passes when that node's own replica lost its documents. The replicas of a shard must agree, and the
# shards together must hold the expected documents.
check_replicas() {
  local expected_document_count="$1" replicas shard core_url count total=0
  replicas="$(solr_request "$solr_url/admin/collections?action=CLUSTERSTATUS&collection=zac" | jq -r '
    .cluster.collections.zac.shards | to_entries[] | .key as $shard | .value.replicas[]
    | "\($shard) \(.base_url // ("http://" + (.node_name | sub("_solr$"; "/solr"))))/\(.core)"')"
  [[ -n "$replicas" ]] || fail "the zac collection has no replicas"

  local -A shard_counts=()
  while read -r shard core_url; do
    count="$(solr_request "$core_url/select?q=*:*&rows=0&distrib=false" | jq -r '.response.numFound')"
    log "documents in replica $core_url of $shard: $count"
    if [[ -v "shard_counts[$shard]" ]]; then
      expect "documents in replica $core_url, like the other replicas of $shard" "${shard_counts[$shard]}" "$count"
    else
      shard_counts[$shard]="$count"
      total=$((total + count))
    fi
  done <<< "$replicas"
  expect "documents in the replicas of all shards together" "$expected_document_count" "$total"
}

index_documents() {
  local first="$1" last="$2" phase="$3"
  local documents
  documents="$(jq -cn --argjson first "$first" --argjson last "$last" --arg phase "$phase" \
    '[range($first; $last + 1) | {id: "upgrade-test-\(.)", upgrade_test: $phase}]')"
  solr_request -H 'Content-Type: application/json' --data-binary "$documents" \
    "$solr_url/zac/update?commit=true" > /dev/null
}

# Workaround: the JVM of the pravega/zookeeper image crashes on the cgroup v2 of newer nodes, such as those of the
# ubuntu-26.04 runners. A chart without the zookeeper env value ignores it, so it is also patched into the SolrCloud.
# The StatefulSet of ZooKeeper does not replace a pod that never gets ready, so the pods without the env are deleted.
zookeeper_env() {
  yq -o json -I 0 '."solr-operator"."zookeeper-operator".zookeeper.env' "$test_values"
}

has_zookeeper_env() {
  jq -e --argjson env "$(zookeeper_env)" '(.containers[0].env // []) | contains($env)' > /dev/null
}

zookeeper_statefulset_has_env() {
  kubectl get statefulset "$solrcloud-solrcloud-zookeeper" -o json 2> /dev/null \
    | jq '.spec.template.spec' | has_zookeeper_env
}

set_zookeeper_env() {
  kubectl patch solrcloud "$solrcloud" --type merge \
    -p "{\"spec\": {\"zookeeperRef\": {\"provided\": {\"zookeeperPodPolicy\": {\"env\": $(zookeeper_env)}}}}}" > /dev/null
  wait_until "the ZooKeeper StatefulSet with the env of the test values" zookeeper_statefulset_has_env
  local pod
  for pod in $(kubectl get pods -l "app=$solrcloud-solrcloud-zookeeper" -o name); do
    if ! kubectl get "$pod" -o json | jq '.spec' | has_zookeeper_env; then
      log "Restarting $pod with the env of the test values"
      kubectl delete "$pod" --wait=false > /dev/null
    fi
  done
}

install_chart_before() {
  local crds_url image_tag values
  crds_url="$(solr_crds_url "$chart_before")"
  mapfile -t values < <(chart_values "$chart_before")
  image_tag="$(solr_image_tag "$chart_before")"

  log "Installing the Solr operator CRDs from $crds_url"
  kubectl create -f "$crds_url"

  log "Installing the chart before the change, with Solr $image_tag"
  helm install "$release" "$chart_before" "${values[@]}" --namespace "$namespace" --wait --timeout 10m
  set_zookeeper_env
  wait_until "ZooKeeper $(zookeeper_image_tag "$chart_before") on every node" \
    zookeeper_nodes_run "$(zookeeper_image_tag "$chart_before")"
  wait_until "Solr $image_tag on every node" solr_nodes_run "$image_tag"
  start_solr_client

  log "Creating the zac collection with the init container command of the chart"
  create_zac_collection "$chart_before"
  wait_until "a healthy zac collection" collection_is_healthy
  solr_request -H 'Content-Type: application/json' \
    --data-binary '{"add-field": {"name": "upgrade_test", "type": "string", "stored": true}}' \
    "$solr_url/zac/schema" > /dev/null
  index_documents 1 "$document_count" before
  check_solr "$image_tag" "$document_count"
}

upgrade_to_chart_after() {
  local crds_url image_tag values solrcloud_generation statefulset_generation
  crds_url="$(solr_crds_url "$chart_after")"
  mapfile -t values < <(chart_values "$chart_after")
  image_tag="$(solr_image_tag "$chart_after")"

  log "Replacing the Solr operator CRDs with $crds_url"
  kubectl replace -f "$crds_url"

  log "Upgrading to the chart after the change, with Solr $image_tag"
  solrcloud_generation="$(generation_of "solrcloud/$solrcloud")"
  statefulset_generation="$(generation_of "statefulset/$solrcloud-solrcloud")"
  helm upgrade "$release" "$chart_after" "${values[@]}" --namespace "$namespace" --wait --timeout 10m
  set_zookeeper_env
  wait_for_operator_reconcile "$solrcloud_generation" "$statefulset_generation"
  wait_until "ZooKeeper $(zookeeper_image_tag "$chart_after") on every node" \
    zookeeper_nodes_run "$(zookeeper_image_tag "$chart_after")"
  wait_until "Solr $image_tag on every node" solr_nodes_run "$image_tag"
  start_solr_client
  check_solr "$image_tag" "$document_count"

  log "Running the init container command of the chart again, as ZAC does on every start"
  create_zac_collection "$chart_after"
  index_documents $((document_count + 1)) $((document_count + 1)) after
  expect "documents after indexing on the new version" $((document_count + 1)) "$(document_count_on "$solr_url")"
}

install_chart_before
upgrade_to_chart_after
log "The Solr of the chart survives the upgrade"
