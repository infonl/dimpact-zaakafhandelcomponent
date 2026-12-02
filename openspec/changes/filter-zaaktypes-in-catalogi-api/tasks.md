One code layer (design D6): one pull request on branch `feature/PZ-13106-...`, footer `Solves PZ-13106`. Before
each commit, run `./gradlew spotlessApply detektApply` and fix what `./gradlew detekt` reports. Log only typed
`LogEvent`s through `ZacLogger`.

## 1. Backend: zaaktype lists filtered by the Catalogi API

- [ ] 1.1 Read the `datumGeldigheid` filter of the catalogi API in the Open Zaak version that `scripts/kind` runs
      (`GeldigheidFilter` in the Open Zaak source) and note its date rule in the PR description (design D4).
- [ ] 1.2 In `ZaaktypeListParameters`, add `datumGeldigheid: LocalDate? = null` with
      `@QueryParam("datumGeldigheid")` as an ISO date (check how other ZTC/ZRC list parameters send a `LocalDate`
      and follow that). Verify with `./gradlew compileKotlin`.
- [ ] 1.3 Add `ZaaktypeListCacheKey(catalogusURI: URI, datumGeldigheid: LocalDate?)` as a data class in its own file
      next to `ZtcClientService`, and change `uriToZaakTypeListCache` to use it (design D2).
- [ ] 1.4 Change `ZtcClientService.listZaaktypen` to `listZaaktypen(catalogusURI: URI, datumGeldigheid: LocalDate? =
      null)`: cache per `ZaaktypeListCacheKey`, send `status=definitief` (`setStatus(ObjectStatusFilter.DEFINITIEF)`)
      and the date on every page request, put each zaaktype in `uuidToZaakTypeCache` as now, and add the date to
      the parameters of the `ZtcRead` log event.
- [ ] 1.5 In `refreshCaches`/`fetchTypes`, keep refreshing the related types from all versions, write the full list
      under the key with `null`, and also fetch today's list and write it under the key with `ZacTime.today()` with
      `putUnlessInvalidated`; a failure of the today fetch is logged and skipped like a failing type (design D3).
      Check that `invalidateZaaktype` and `clearZaaktypeCache` still remove every list entry.
- [ ] 1.6 Align `ZaakType.isNuGeldig()` in `ZaakTypeExtensions.kt` with the rule found in 1.1 (design D4).
- [ ] 1.7 `ZaaktypeRestService`: read the list with `datumGeldigheid = ZacTime.today()` in `listZaaktypen` and
      `readZaaktype`, and remove `!concept && isNuGeldig()` from `isOfferedForZaakCreation` (design D5).
- [ ] 1.8 `ZaakKoppelenRestService.listZaaktypesToLink`: read the today list and remove the `concept` and
      `isNuGeldig` filters.
- [ ] 1.9 `HealthCheckService.controleerZaaktypes`: read the today list and remove the `concept` and `isNuGeldig`
      filters; keep the BPMN filter.
- [ ] 1.10 Leave `ZaaktypeConfigurationRestService` and `ZaakTaskDueDateEmailNotificationService` on the list of all
      versions; check that they compile against the new signature without change.
- [ ] 1.11 Unit tests in `ZtcClientServiceTest`: the request carries `status=definitief`, with and without
      `datumGeldigheid`; the list of one date does not answer another date or the full list; a second call on the
      same day makes no request; a call on the next day (mock `ZacTime`) makes a new request; the refresh fills both
      keys; a failing today fetch does not stop the refresh. In `ZtcClientServiceCacheInvalidationTest`: a zaaktype
      invalidation removes both lists. Verify with
      `./gradlew test --tests "nl.info.client.zgw.ztc.*"`.
- [ ] 1.12 Unit tests for `isNuGeldig` on begin = today, begin = tomorrow, einde = yesterday, einde = today,
      einde = tomorrow and no einde, following 1.1.
- [ ] 1.13 Update `ZaaktypeRestServiceTest`, `ZaakKoppelenRestServiceTest` and `HealthCheckServiceTest`: the service
      asks for the today list, and no longer filters concept or expired zaaktypes itself (a mocked list with such a
      zaaktype now passes through, because Open Zaak would not return it). Verify with
      `./gradlew test --tests "nl.info.zac.app.zaak.*" --tests "nl.info.zac.healthcheck.*"`.
- [ ] 1.14 Run the itests that cover the endpoints (`ZaakKoppelenRestServiceTest`, `HealthCheckRestServiceTest`,
      `ZaaktypeConfigurationRestServiceTest`, `ZaakRestServiceTest` for zaak aanmaken) and check the results are
      unchanged. Verify with `KIND_PORT_OFFSET=2000 ./gradlew itest --tests "nl.info.zac.itest.<Test>"`.
- [ ] 1.15 On the local kind stack, open Zaak aanmaken, Zaak koppelen, the Inrichtingscheck and the beheer of the
      zaakafhandelparameters, and check that they list the same zaaktypes as on `main`; in the ZAC log (fine level)
      see one zaaktype list request with `datumGeldigheid` and one without.
