## Why

A reindex takes hours on an environment with many zaken. Lists and search results are incomplete during that time. Most
of the time goes to calls to Open Zaak: 7 to 8 calls for each zaak and 5 for each document.

## What Changes

- Read a page of zaken with all relations in one call (`expand`), and fall back to separate calls for a page that
  cannot be read that way.
- Process two pages of zaken at the same time.
- Convert the documenten that the list returns, without reading each one again.
- Read the zaken of a page of taken or documenten, and the documenten of a page of zaken, with one `_zoek` call.
- Keep users, groups and recently read zaken in a cache that lives as long as the reindex.

## Capabilities

### Modified Capabilities
- `solr-reindexing-performance`: fewer calls for each indexed object.

## Impact

- `ZrcClient`, `DrcClient`, `ReindexSupportService`, `ZaakGedrevenReindexService` and the zoekobject converters.
- The REST API and the configuration do not change.
- The indexed data does not change, except for a zaak with more than 100 rollen or zaakobjecten: a reindex now reads
  all of them, and before only the first 100.
