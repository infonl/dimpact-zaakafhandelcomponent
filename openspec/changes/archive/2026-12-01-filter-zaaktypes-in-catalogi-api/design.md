## Context

`ZtcClientService.listZaaktypen(catalogusURI)` reads every page of `GET /zaaktypen?catalogus=…` and caches the
result as one list per catalogus in `uriToZaakTypeListCache`. It also puts each zaaktype in `uuidToZaakTypeCache`.
`refreshCaches` fills the same list, and uses its zaaktype URIs to refresh the related types (statustypen,
resultaattypen, besluittypen, informatieobjecttypen, eigenschappen, roltypen). `invalidateZaaktype` removes all
cached lists.

Five callers use the list on `main`:

| Caller | Endpoint / job | Filter in ZAC today |
|---|---|---|
| `ZaaktypeRestService.listZaaktypen` / `readZaaktype` | `GET /rest/zaaktypen`, `GET /rest/zaaktypen/{uuid}` (zaak aanmaken) | `!concept && isNuGeldig()` + rights + configuration |
| `ZaakKoppelenRestService.listZaaktypesToLink` | `GET /rest/zaken/gekoppelde-zaken/zaaktypen` | rights, `!concept`, `isNuGeldig()` |
| `HealthCheckService.controleerZaaktypes` | `GET /rest/health-check/zaaktypes` (inrichtingscheck) | `!concept`, `isNuGeldig()`, not BPMN |
| `ZaaktypeConfigurationRestService.listRestZaaktypeConfigurationOverzichten` | beheer zaakafhandelparameters | none (all versions; filter options are built from all of them) |
| `ZaakTaskDueDateEmailNotificationService.sendZaakDueDateEmailNotifications` | due date e-mail job | none (all versions) |

The Catalogi API 1.3.1 spec in `src/main/resources/api-specs/zgw/ztc-openapi.yaml` offers on `/zaaktypen`:
`catalogus`, `datumGeldigheid`, `identificatie`, `identificatie__icontains`, `omschrijving__icontains`, `status`
(`alles`/`concept`/`definitief`, default `definitief`), `trefwoorden`, `page`, `pageSize` (max 500).
`ZaaktypeListParameters` sends only `catalogus`, `page` and `pageSize`; `status` is inherited from
`AbstractZtcListParameters` but not set.

## Goals / Non-Goals

**Goals:**
- Open Zaak decides publicatiestatus and geldigheid of the zaaktype lists; ZAC removes its own `concept` and
  `isNuGeldig` filters on these lists.
- The three "today" screens receive only today's versions from Open Zaak.
- The other uses behave as now.
- The cache never answers with a list of the wrong day.

**Non-Goals:**
- Filtering on rights (`policyService`), on the ZAC configuration, or on the process engine: those are ZAC data,
  not register data.
- Moving the beheer screen filters (`zaaktypeIdentificatie`, `isNuGeldig`, geldigheid ranges, search) to Open
  Zaak. The screen builds its filter options (`filterZaaktypes`) from all versions, so it needs the full list
  anyway, and `omschrijving__icontains`/`identificatie__icontains` are marked **EXPERIMENTEEL** in the API.
- Informatieobjecttypen of a zaak (`EnkelvoudigInformatieObjectRestService.listInformatieobjecttypesForZaak`,
  filtered on `isNuGeldig` in ZAC). They may come from other catalogi and are read one by one from the
  per-UUID cache; the `zaaktype` filter on `/informatieobjecttypen` is **EXPERIMENTEEL**. A separate item can pick
  this up once that filter is stable.
- Besluittypen, statustypen, resultaattypen and roltypen are read per zaaktype version; ZAC does not filter them on
  geldigheid, so there is nothing to move.

## Decisions

### D1: One list function with an optional geldigheid date

`ZtcClientService.listZaaktypen(catalogusURI: URI, datumGeldigheid: LocalDate? = null)` (default parameter, no
overload, per the Kotlin rules). `null` means all definitieve versions. The three "today" callers pass
`ZacTime.today()`. `ZaaktypeListParameters` gets a `datumGeldigheid: LocalDate?` (`@QueryParam("datumGeldigheid")`,
ISO date) and the list request always calls `setStatus(ObjectStatusFilter.DEFINITIEF)`.

*Alternative:* derive today's list from the cached full list in ZAC (no extra request). Rejected: it keeps the
geldigheid rule in ZAC, which is what the item and the guidance ("lean fully on the registers") ask to remove.

*Alternative:* a separate `listNuGeldigeZaaktypen(catalogusURI)`. Rejected: same behaviour with one parameter is
simpler and keeps one place that builds the request.

### D2: Cache key is catalogus plus date

`uriToZaakTypeListCache` becomes `Cache<ZaaktypeListCacheKey, List<ZaakType>>` with
`data class ZaaktypeListCacheKey(val catalogusURI: URI, val datumGeldigheid: LocalDate?)` in its own file. The
date is part of the key, so after midnight a request for today misses the cache and fetches the new list; the
entry of yesterday is no longer read and expires through `expireAfterAccess`. `invalidateZaaktype` and
`clearZaaktypeCache` already remove every list entry (`{ _, _ -> true }`), so they cover both keys. The
`uuidToZaakTypeCache` is filled from both lists, as now.

The cache statistics on the admin page show the cache under the same name; it can now hold two entries per
catalogus (three around midnight, until the old one expires).

### D3: The refresh fills both lists

`refreshCaches` keeps fetching all definitieve versions for the related types, and fetches today's list too, with
`putUnlessInvalidated` under the today key. This costs one more paged request per refresh (usually one page), and
makes the first request of zaak aanmaken a cache hit. A failure of the today fetch is handled like a failing type:
it is logged and the list is filled on demand.

### D4: ZAC's `isNuGeldig` follows Open Zaak

Open Zaak's `datumGeldigheid` filter keeps a type when `beginGeldigheid <= date` and (`eindeGeldigheid` is null or
`eindeGeldigheid >= date`): the einde geldigheid day itself is still valid. ZAC's `ZaakType.isNuGeldig()` treats
it as no longer valid (`eindeGeldigheid.isAfter(today)`). After this change the lists come from Open Zaak, so the
`isNuGeldig` flag in `RestZaaktype`, `RestZaaktypeOverzicht` and `RestZaaktypeBeheerOverzicht` (and the beheer
filter on it) must use the same rule, or a version listed for zaak aanmaken would show as "not valid" on its last
day. The implementer first checks the rule in the Open Zaak source of the version in `scripts/kind` (the
`GeldigheidFilter` of the catalogi API) and aligns `isNuGeldig` to what it finds. `InformatieObjectType.isNuGeldig`
is out of scope (D-non-goal) and is not changed.

### D5: Removed ZAC filters

- `ZaaktypeRestService.isOfferedForZaakCreation`: drop `!concept && isNuGeldig()`; both endpoints read the today
  list, so `readZaaktype` of an expired or concept version still gives `404`.
- `ZaakKoppelenRestService.listZaaktypesToLink`: drop `.filter { !it.concept }` and `.filter { it.isNuGeldig() }`.
- `HealthCheckService.controleerZaaktypes`: drop both filters; keep the BPMN filter.

### D6: One code layer

The change is a small backend change of one client, three callers and their tests; no frontend or REST contract
changes. Splitting it would not make the review easier.

## Risks / Trade-offs

- [One more list request per catalogus per day] → The refresh fetches it with the other types; the responses of
  the three screens get smaller, and the work per request in ZAC (rights, `findConfiguration` per zaaktype) runs on
  fewer zaaktypes.
- [The last day of a version] → D4: if Open Zaak counts the einde day as valid and a new version starts on that
  same day, both versions are listed on that day, as Open Zaak itself says both are valid. ZAC shows what the
  register says.
- [Time zone] → `ZacTime.today()` is the date in ZAC's time zone, which is also what `isNuGeldig` uses now; Open
  Zaak compares the date as given.
- [Open Zaak that ignores `datumGeldigheid`] → Every supported Open Zaak version implements it (Catalogi API 1.0+);
  the unit tests assert the query parameter, the itest asserts the result.

## Migration Plan

No data migration. Deploying the new version replaces the cache; the first refresh fills both lists. Rollback is
the previous image.

## Assumptions

- The item says zaak koppelen shows "definitieve zaaktypes, ook verlopen versies". The code on `main` filters on
  `isNuGeldig()` too, so zaak koppelen shows only today's versions. "Werken zoals nu" is read as the code on
  `main`: zaak koppelen uses the today list.
- "Lean fully on the registers" is applied to every filter on publicatiestatus and geldigheid of zaaktype lists;
  rights, configuration and process engine checks stay in ZAC because Open Zaak does not know them.
- `status=definitief` is sent explicitly although it is Open Zaak's default, so the behaviour does not depend on a
  default of the register.
- Whether the beheer screen should show concept zaaktypes is not asked; it keeps showing definitieve versions only,
  as now.
- The acceptance criterion "als dat aantoonbaar minder data … oplevert" is met by smaller list responses for the
  three screens; the design does not add a benchmark. The test data in `scripts/kind` has few versions, so the gain
  is visible only in catalogi with many expired versions.
- The `isNuGeldig` alignment (D4) is a small, intended behaviour change on one day per version; it is part of this
  change so that list and flag agree.
