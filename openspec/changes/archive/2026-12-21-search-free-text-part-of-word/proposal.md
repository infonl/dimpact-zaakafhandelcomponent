## Why

A search on a free-text field finds whole words only. In the werkvoorraad, 'regressie' in the omschrijving filter
does not find the zaken named 'Regressietest' ([PZ-13834](https://dimpact.atlassian.net/browse/PZ-13834)). The
free-text fields are indexed with Dutch stemming, which also shortens the indexed words ('bouwvergunning' becomes
'bouwvergunn'), so a wildcard on those fields cannot find every word that contains the searched word.

## What Changes

- Solr schema version 10 adds an unstemmed copy of every free-text search field, and fills the existing `text_rev`
  field with the same fields as `text`, for the search on all text.
- A searched word also matches as part of a longer word in that copy. Every searched word must match. The search
  on whole words stays as an alternative, so no row that it found before is lost.
- The reindex runs by hand per environment, as for schema versions 8 and 9. Until then a search on an existing row
  finds whole words only, as before.

## Capabilities

### New Capabilities
- `zoeken-vrije-tekst`: how a searched text matches the free-text fields of zaken, taken and documenten.

### Modified Capabilities
(none)

## Impact

- `ZoekVeld`: each free-text field names its unstemmed copy.
- `SearchService`: the filter query of a free-text field.
- `SolrSchemaV10`: the new fields and copy fields.
- Deployment: a manual reindex of `ZAAK`, `TAAK` and `DOCUMENT`, see `docs/development/managingSolr.md`.
