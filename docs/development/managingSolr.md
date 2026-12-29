# Managing the Solr search engine

ZAC uses Solr as the search engine. It is used both for search functionality and for lists like the 
various 'werkvoorraden' in ZAC. It is run as a separate service, both in the local
[kind](installKind.md) setup and in the Kubernetes setup.

The ZAC Solr index contains the following ZAC object types:
- zaken
- tasks
- documents

## Solr authentication

Solr rejects unauthenticated requests. It uses the
[Solr basic authentication plugin](https://solr.apache.org/guide/solr/latest/deployment-guide/basic-authentication-plugin.html),
configured through a `security.json` file, and ZAC authenticates every request it makes to Solr with the
credentials from the `SOLR_USERNAME` and `SOLR_PASSWORD` environment variables.
ZAC fails to start when these are not set.

### Local kind setup

The local kind stack runs a standalone Solr with a `security.json` that `./start-kind.sh` generates for one user:
`SOLR_USERNAME` (default `zac`) with the [password](installKind.md#passwords) `SOLR_PASSWORD`, from 1Password or your
`.env` file. ZAC in the cluster gets the same credentials. Use them to log in to the Solr admin UI on http://localhost:8983.

To read the password:

```shell
kubectl --context kind-zac -n zac get secret zac-dev-generated -o jsonpath='{.data.solr-password}' | base64 -d
```

### Kubernetes setup

There are two ways to run Solr in Kubernetes, and they get their credentials differently.

#### External Solr (`solr.url` set)

Set `solr.username` and `solr.password` in the Helm values. They end up in the ZAC Kubernetes secret,
and ZAC authenticates every Solr request with them. Configure the matching user in the `security.json`
of that Solr instance yourself.

#### Solr deployed by the chart through the Solr operator

The Solr operator needs its CRDs in the cluster, and a cluster administrator installs and upgrades them by hand. See
[Solr operator CRDs](../../charts/zac/README.md#solr-operator-crds) in the README of the chart.

No Solr credentials are configured at all. The chart enables basic authentication on the `SolrCloud`
resource (`solrSecurity.authenticationType: Basic`) and the Solr operator bootstraps a `security.json`
with three accounts and random passwords:

| Account | Role | Used by |
|---|---|---|
| `admin` | `admin`: everything, including the schema, the index and creating the `zac` collection | ZAC and its init container |
| `k8s-oper` | `k8s`: probes, metrics, cluster status and replica management | the Solr operator and the pod probes |
| `solr` | `users`: read-only access | nobody; it exists because the operator creates it |

The operator writes the passwords to the secret `<solrcloud>-solrcloud-security-bootstrap`, under keys
named after the accounts. The chart points `SOLR_PASSWORD` of the ZAC container and its init container
at the `admin` key of that secret, and sets `SOLR_USERNAME` to `admin`. Every other request is rejected
(`blockUnknown` is on), including the liveness and readiness probes, which therefore run as `k8s-oper`
(`probesRequireAuth`).

To log in to the Solr admin UI, read the admin password from the cluster:

```shell
kubectl get secret <solrcloud>-solrcloud-security-bootstrap -o jsonpath='{.data.admin}' | base64 --decode
```

The operator bootstraps the `security.json` only when ZooKeeper has none yet, and it never updates it
afterwards. To change a password, set it through the
[Solr security API](https://solr.apache.org/guide/solr/latest/deployment-guide/basic-authentication-plugin.html#editing-basic-authentication-plugin-configuration)
as `admin` first, and then put the new password in the bootstrap secret by hand so that ZAC, which
reads it from there, keeps working. The same holds for `k8s-oper`, whose password also lives in the
`<solrcloud>-solrcloud-basic-auth` secret the operator reads.

## Update the Solr search index manually

When running ZAC locally (and not in Kubernetes) the ZAC Solr search index is not automatically regularly updated.

In order to see content in e.g. the 'werklijsten' in ZAC you will need to update the Solr search index manually whenever you have changed relevant content.

You can use the [Solr indexing script](../../scripts/solr/reindex-zac-solr-data.sh) to reindex data in the Solr index.

## Trigger ZAC to reindex the Solr search index on startup

For some code changes in ZAC the Solr index needs to be reindexed for a certain object type.
This is the case for example when the ZAC Solr schema it updated.

In order to have ZAC reindex the Solr index on startup do the following:
1. Add a new ZAC 'Solr schema update' class to the `net.atos.zac.solr.schema` package.
2. Implement the `getTeHerindexerenZoekObjectTypes` method in this class so that it updates the 
correct object type.
3. If required add unit and/or integration tests.

Now when ZAC is deployed it will check on startup in Solr the current version of the ZAC Solr schema 
and if it is behind (which it is in this case) it will automatically update it to the latest version
by running the Solr schema update which was created.

## Trigger a reindex on a running environment, without a restart

A Solr schema update that adds fields but deliberately reindexes nothing at startup (an empty
`teHerindexerenZoekObjectTypes`, as used by `SolrSchemaV8`, `SolrSchemaV9` and `SolrSchemaV10`) leaves the new
fields empty on existing documents until a reindex is run by hand. That reindex needs no extra tooling:
`IndexingAdminRestService` exposes it as an internal endpoint.

- `GET /rest/internal/indexeren/herindexeren/{type}` reindexes one `ZoekObjectType` (`ZAAK`, `TAAK` or
  `DOCUMENT`)
- `GET /rest/internal/indexeren/herindexeren` reindexes everything

Both run asynchronously and answer `202 Accepted` immediately, or `409 Conflict` when a reindex of that type
is already running. They are `@InternalEndpoint`s: they are not reachable from the frontend and require the
API key checked by `ZacApiKeyAuthFilter`.

Reindex per type rather than all at once, in the order `ZAAK`, `TAAK`, `DOCUMENT`, so that a long-running
document reindex does not delay the zaak rows, which are the ones users notice first.

A reindex reads each page of zaken together with their rollen, status, resultaat, zaakobjecten, eigenschappen and
zaakinformatieobjecten in one call, through the `expand` parameter of the Zaken API. When that call fails, for example
because one zaak of the page has a zaakgeometrie that ZAC does not support, ZAC logs `Cannot read a page of zaken with
their relations; reading them one by one` and reads that page in the slower way. The reindex continues. Only when the
log has this line for every page does something need attention: Open Zaak then does not support this `expand`.

The same applies to `Cannot read the data of a page in one call; reading it one by one`, which is about the `_zoek`
calls for the zaken of a page of taken or documenten, and for the documenten of a page of zaken.

### Deployment prerequisite for searching part of a word

`SolrSchemaV10` adds an unstemmed copy of the free-text search fields, so that a searched word also finds the
words that it is part of: 'regressie' finds 'Regressietest'. Until the reindex above has run, existing rows
have no such copy, and a search finds them on whole words only, as before.

### Deployment prerequisites for zaakspecifieke autorisatie

`SolrSchemaV9` adds the medewerkers individually authorised for a zaak to the zaak, taak and document rows,
which is what keeps a zaakspecifiek geautoriseerde zaak visible in werklijsten and zoekresultaten to the
medewerkers individually authorised for it: its current behandelaar and every medewerker holding the
`Zaakspecifiek geautoriseerde medewerker` rol on it. Until the reindex above has run, existing rows carry
none, which the filter query reads as "not authorised" - it fails closed, never open.

The catalogus must define both the `ZAAK_GEAUTORISEERD` eigenschap and the `Zaakspecifiek geautoriseerde
medewerker` roltype for a zaaktype before any of its zaken can be marked; see
[accessControlPolicies.md](../solution-architecture/accessControlPolicies.md).

Separately, `recordmanager` and `beheerder` reach zaakspecifiek geautoriseerde zaken only by being granted the
`zaakspecifiek_geautoriseerd` application role for the zaaktype in PABC; there is no rule for those roles in
the OPA policies. Configuring that mapping per environment is a prerequisite, not a nicety: without it a
flagged zaak whose behandelaar is removed outside ZAC is reachable by nobody.
