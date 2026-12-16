---
status: accepted
date: 2026-12-17
decision-makers: Team Genève
tags: [solr, helm, security]
---

# Keep the ZooKeeper image of the zookeeper-operator until the operator is replaced

## Context and Problem Statement

The ZAC Helm chart deploys Solr with the Solr operator, which runs ZooKeeper through the pravega zookeeper-operator.
Its last release, 0.2.15, dates from April 2023: the `pravega/zookeeper` image runs ZooKeeper 3.7.1 on Java 11, and
the Helm hooks of its chart use the `lachlanevenson/k8s-kubectl` image of Kubernetes 1.25. Trivy reports more than
600 critical and high vulnerabilities in these images, and none will be fixed. Adobe maintains a fork of the
zookeeper-operator that releases about every two months; the Solr operator project discusses moving to it in
[apache/solr-operator#851](https://github.com/apache/solr-operator/issues/851), but has not decided yet. Can we run
ZooKeeper and the hooks on maintained images while the pravega zookeeper-operator stays? See
[PZ-13818](https://dimpact.atlassian.net/browse/PZ-13818).

## Decision Drivers

* No unmaintained images in the chart
* ZooKeeper stays correct when a node stops or the cluster scales down
* Existing installations upgrade with `helm upgrade`, without manual steps
* Follow the Solr operator when it chooses a zookeeper-operator

## Considered Options

* Maintained hook image, and the pravega ZooKeeper image until the zookeeper-operator is replaced
* Maintained hook image, and the ZooKeeper image of the Adobe fork with the pravega zookeeper-operator
* The Adobe zookeeper-operator and its chart instead of the pravega ones

## Decision Outcome

Chosen option: "Maintained hook image, and the pravega ZooKeeper image until the zookeeper-operator is replaced",
because the ZooKeeper image of the Adobe fork does not work correctly under the pravega zookeeper-operator, and
replacing the operator needs manual steps in every installation.

* The hooks of the pravega zookeeper-operator chart run the `alpine/kubectl` image of the newest Kubernetes line. The
  hook scripts need a shell, and that project only rebuilds its newest line. The hooks only list API resources and
  ZookeeperClusters.
* ZooKeeper keeps running the `pravega/zookeeper` image.
* The ZooKeeper image changes together with the zookeeper-operator, when the Solr operator moves to another one or
  when we decide to replace it ourselves.

### Consequences

* Good, because the hooks no longer run an image of Kubernetes 1.25.
* Good, because the upgrade test (`scripts/helm/test-solr-operator-upgrade.sh`) checks that every ZooKeeper node runs
  the image of the chart and is ready, so the later change of the ZooKeeper image is tested.
* Bad, because the vulnerabilities of the `pravega/zookeeper` and `pravega/zookeeper-operator` images stay.
* Bad, because kubectl in the hooks is newer than the version skew policy of Kubernetes allows for older clusters.

### Confirmation

Not checked automatically. The upgrade test checks that every ZooKeeper node runs the image of the chart and is
ready, but not whether that image works with the zookeeper-operator when a node stops or the cluster scales down.

## Pros and Cons of the Options

### Maintained hook image, and the pravega ZooKeeper image

* Good, because nothing changes for ZooKeeper in existing installations.
* Bad, because ZooKeeper stays on an unmaintained image.

### The ZooKeeper image of the Adobe fork with the pravega zookeeper-operator

* Good, because ZooKeeper would run version 3.9 on a current Java and Debian release, with only a `helm upgrade`.
* Bad, because the scripts of the image read `logback.xml` and `logback-quiet.xml` from the ConfigMap that the
  operator writes, and the pravega operator only writes the log4j files of ZooKeeper 3.7. Without them, the
  ZooKeeper client in the scripts logs at DEBUG level on standard output, which breaks the cluster size that the
  teardown script reads when a node stops, so a node that leaves is not removed from the quorum. The server logs at
  DEBUG level too.
* Bad, because the Solr operator offers no way to add files to that ConfigMap.

### The Adobe zookeeper-operator and its chart

* Good, because the operator and ZooKeeper are both maintained, and its chart has no kubectl hooks.
* Bad, because existing installations need manual steps: the operator elects its leader with a Lease instead of a
  ConfigMap, and the ZooKeeper image must be pinned before the operator changes.
* Bad, because the chart would differ from the Solr operator chart that it depends on.

## More Information

* [Adobe zookeeper-operator](https://github.com/adobe/zookeeper-operator)
* Revisit this decision when the Solr operator chooses a zookeeper-operator.
