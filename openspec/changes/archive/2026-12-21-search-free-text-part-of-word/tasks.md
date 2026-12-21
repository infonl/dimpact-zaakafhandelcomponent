## 1. Backend

- [x] 1.1 `SolrSchemaV10` adds an unstemmed copy of the free-text fields and fills `text_rev`, with a unit test that
      checks that `text_rev` gets the same fields as `text`.
- [x] 1.2 `SearchService` matches each searched word as a whole word or as part of a word, with unit tests for the
      filter query.
- [x] 1.3 Integration test: the omschrijving and all text find a zaak on part of a word, also where Dutch stemming
      shortens that word.

## 2. Docs

- [x] 2.1 `managingSolr.md`: the manual reindex after schema version 10.
- [x] 2.2 Gebruikershandleiding, *Werking van zoeken op zaken*: a search term also finds the words it is part of.
