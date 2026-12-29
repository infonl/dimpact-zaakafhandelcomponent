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

### The zaak of a document that has more than one zaak
A document is indexed once, with the fields of the zaak that claims it first. The zaken of one page already ran at the
same time, so that zaak could already differ for each reindex. With two pages at once this also applies to zaken on
those two pages. An order between the pages would make them wait for each other, so this change accepts the difference.

### `_zoek` without the rollen
The Zaken API takes most of its time for the rollen. Taken and documenten only need the rollen of a zaakspecifiek
geautoriseerde zaak, so `_zoek` expands only the eigenschappen, and the rollen of such a zaak are read when needed.

### Measured and not done
- Pages of 250 or 500 zaken: the time for each zaak stays the same or increases.
- Several pages of taken or documenten at the same time: no reliable gain, because the calls for each document already
  use the eight conversions that run at the same time.
- Taken with all their variables in one Flowable query: slower than a query for each taak.
- All links between documenten and besluiten or zaken in one call: the APIs return these lists without pages, so the
  response grows with the environment.
