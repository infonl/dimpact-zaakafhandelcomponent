---
status: accepted
date: 2026-12-17
decision-makers: Team Genève
tags: [solr, helm, security]
---

# Run ZooKeeper from the Adobe fork of the zookeeper-operator

## Context and Problem Statement

The ZAC Helm chart deploys Solr with the Solr operator, which runs ZooKeeper through the pravega zookeeper-operator.
Its last release, 0.2.15, dates from April 2023: the `pravega/zookeeper` image runs ZooKeeper 3.7.1 on Java 11, and
the Helm hooks of its chart use the `lachlanevenson/k8s-kubectl` image of Kubernetes 1.25. Trivy reports more than
600 critical and high vulnerabilities in these images, and none will be fixed. Adobe maintains a fork of the
zookeeper-operator that releases about every two months; the Solr operator project discusses moving to it in
[apache/solr-operator#851](https://github.com/apache/solr-operator/issues/851), but has not decided yet. How do we
run ZooKeeper on maintained images? See [PZ-13818](https://dimpact.atlassian.net/browse/PZ-13818).

## Decision Drivers

* No unmaintained images in the chart
* Existing installations upgrade with `helm upgrade`, without manual steps
* Follow the Solr operator when it chooses a zookeeper-operator

## Considered Options

* The ZooKeeper image of the Adobe fork, with the pravega zookeeper-operator
* The Adobe zookeeper-operator and its chart instead of the pravega ones
* Wait until the Solr operator moves to another zookeeper-operator

## Decision Outcome

Chosen option: "The ZooKeeper image of the Adobe fork, with the pravega zookeeper-operator", because it replaces the
images with the vulnerabilities, and existing installations only need a `helm upgrade`, which rolls the ZooKeeper
pods to the new image one by one.

* ZooKeeper runs the `ghcr.io/adobe/zookeeper-operator/zookeeper` image, pinned by digest and updated by Renovate.
* The hooks of the pravega zookeeper-operator chart run the `alpine/kubectl` image of the newest Kubernetes line,
  because the hook scripts need a shell and that project only rebuilds its newest line. The hooks only list API
  resources and ZookeeperClusters.
* The pravega zookeeper-operator itself stays, until the Solr operator moves to another one.

### Consequences

* Good, because ZooKeeper runs version 3.9 on a current Java and Debian release.
* Good, because the upgrade test (`scripts/helm/test-solr-operator-upgrade.sh`) checks that ZooKeeper moves to the
  image of the chart and that Solr keeps its data.
* Bad, because the pravega zookeeper-operator runs a ZooKeeper image that was built for the Adobe operator, a
  combination that neither project tests.
* Bad, because the pravega zookeeper-operator image keeps its vulnerabilities.
* Bad, because kubectl in the hooks is newer than the version skew policy of Kubernetes allows for older clusters.

### Confirmation

The ZooKeeper and hook images in `charts/zac/values.yaml`, and the ZooKeeper check of the
`Helm chart Solr operator upgrade` workflow.

## Pros and Cons of the Options

### The ZooKeeper image of the Adobe fork, with the pravega zookeeper-operator

* Good, because only the ZooKeeper image changes, which the Solr operator supports through its SolrCloud resource.
* Bad, because the zookeeper-operator image stays unmaintained.

### The Adobe zookeeper-operator and its chart

* Good, because the operator is maintained too, and its chart has no kubectl hooks.
* Bad, because existing installations need manual steps: the operator elects its leader with a Lease instead of a
  ConfigMap, and the ZooKeeper image must be pinned before the operator changes.
* Bad, because the chart would differ from the Solr operator chart that it depends on.

### Wait for the Solr operator

* Good, because the Solr operator would choose and test the zookeeper-operator.
* Bad, because there is no date, and the vulnerabilities stay until then.

## More Information

* [Adobe zookeeper-operator](https://github.com/adobe/zookeeper-operator)
* Revisit this decision when the Solr operator chooses a zookeeper-operator.
