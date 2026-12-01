## Why

ZAC reads all zaaktypes of the default catalogus from Open Zaak with `ZtcClientService.listZaaktypen` and then
filters them itself on `concept` and on their geldigheid
([PZ-13106](https://dimpact.atlassian.net/browse/PZ-13106), found in the review of PZ-11837). The Catalogi API can
do both filters itself. Open Zaak returns only definitieve zaaktypes by default, so the filter `!concept` in ZAC
never removes anything. With `datumGeldigheid` Open Zaak returns only the versions that are valid on that date.

A catalogus keeps every version of a zaaktype, so the list grows with each published change. Three screens use
only the versions that are valid today: zaak aanmaken, zaak koppelen and the inrichtingscheck. They now receive all
versions and throw most of them away. The registers (Open Zaak) are the source of truth for publicatiestatus and
geldigheid, so ZAC must ask them for exactly the list it needs.

## What Changes

- ZAC asks the Catalogi API for the zaaktypes it needs:
  - `status=definitief` is sent explicitly on every zaaktype list request, so ZAC no longer depends on a default
    of Open Zaak, and the `!concept` filters in ZAC are removed.
  - Zaak aanmaken (`GET /rest/zaaktypen` and `GET /rest/zaaktypen/{uuid}`), zaak koppelen
    (`GET /rest/zaken/gekoppelde-zaken/zaaktypen`) and the inrichtingscheck (`GET /rest/health-check/zaaktypes`)
    read the list with `datumGeldigheid` set to today, and no longer filter on geldigheid themselves.
  - The beheer of the zaakafhandelparameters, the e-mails about the due dates of zaken and the cache refresh keep
    the list of all definitieve versions.
- The cache of zaaktype lists is keyed on the catalogus **and** the geldigheid date, so the list of today is never
  answered from a list of another day. Invalidation by a notification still removes all cached lists.
- The cache refresh fills the list of today next to the list of all versions, so the first request of a screen is
  answered from the cache.
- ZAC's own `isNuGeldig` check of a zaaktype follows the date rule of Open Zaak's `datumGeldigheid` filter, so the
  `isNuGeldig` flag that the screens show agrees with the lists that Open Zaak returns.

No REST path, JSON payload, database table or frontend changes.

## Capabilities

### New Capabilities
- `zaaktype-list-from-catalogi-api`: which zaaktypes ZAC asks the Catalogi API for, per use, and how it caches those
  lists.

### Modified Capabilities
- `cache-refresh-proces`: the refresh also fills the list of zaaktypes that are valid today.

## Impact

- Backend: `ZaaktypeListParameters`, `ZtcClientService` (list cache key, refresh), `ZaakTypeExtensions.isNuGeldig`,
  `ZaaktypeRestService`, `ZaakKoppelenRestService`, `HealthCheckService`, with their unit tests.
- Open Zaak: one extra paged zaaktype list request per catalogus per day (the list of today), against smaller
  responses for the three screens.
- No frontend, REST API, OpenAPI, test-data script or database change.
