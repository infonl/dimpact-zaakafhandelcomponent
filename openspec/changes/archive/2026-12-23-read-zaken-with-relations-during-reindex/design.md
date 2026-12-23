## Decisions

### Refuse an incomplete response
Without its eigenschappen, a zaakspecifiek geautoriseerde zaak looks like a zaak that everyone may see. The reader
therefore compares the number of expanded relations with the number of references in the zaak itself, and throws when
they differ. The page then takes the slower path.

### Fall back per page
One zaak with an unsupported zaakgeometrie or zaakobject makes the whole response unreadable. Only the page of that
zaak falls back, so that only that zaak is lost, as before.

### A cache per reindex
An application-wide cache needs invalidation and can give live indexing stale data. An explicit object for each reindex
has neither problem. A zaak stays in it for one minute at most, because a zaak can change during a long reindex.

### Two pages at the same time, on a separate dispatcher
A page waits for its own conversions. On one shared dispatcher the pages could take every thread that the conversions
need. In measurements with 3,000 zaken more than two pages at once gave little extra speed.
