# Tasks

One code layer (design D5): one pull request on branch `feature/PZ-12617-bpmn-bewaartermijn-correct-berekenen-bij`,
footer `Solves PZ-12617`. Before each commit, run `./gradlew spotlessApply detektApply` and fix what
`./gradlew detekt` reports. Log only typed `LogEvent`s through `ZacLogger`.

## 1. Backend: BPMN zaken follow the same brondatum rules as CMMN zaken

- [x] 1.1 In `UpdateZaakJavaDelegate`, add the optional field `brondatum: Expression?` and pass the resolved date to
      `ZgwApiService.closeZaak(..., brondatum = ...)` when the zaak is closed (design D1, D2). Add the date resolution
      (`LocalDate`, `java.util.Date`, ISO date string, ISO date-time string, `null`/blank as no date, else an error) as
      an extension in `ExpressionExtensions.kt`. Verify with `./gradlew compileKotlin`.
- [x] 1.2 Extend `UpdateZaakJavaDelegateTest` with given/when/then scenarios for: no `brondatum` field, a blank value,
      a `LocalDate`, an ISO date string, an ISO date-time string with offset (converted in the ZAC zone) and an
      unsupported value; and that a status change without `resultaattypeOmschrijving` ignores `brondatum`. Verify
      with `./gradlew test --tests "net.atos.zac.flowable.delegate.UpdateZaakJavaDelegateTest"`.
- [x] 1.3 Document the `brondatum` field in `docs/manuals/bpmn-guide/README.md` under the close/update zaak service
      task: optional, accepted formats, only used for afleidingswijze 'Eigenschap', not before the einddatum, and that
      without it the recordmanager sets the brondatum later with 'Brondatum zetten'. Add an XML example with an
      expression.
- [x] 1.4 Add itest seed data (design D4): a resultaattype with afleidingswijze 'Eigenschap' and its eigenschap on a
      BPMN test zaaktype in `scripts/kind/seed/openzaak/database/`, plus constants in `ItestConfiguration.kt`. Check
      with `git grep` that no existing itest asserts the old resultaattype list of that zaaktype.
- [x] 1.5 Add an itest BPMN process in `src/itest/resources/bpmn/` whose close service task reads
      `resultaattypeOmschrijving` and `brondatum` from process variables, and register it for the zaaktype of 1.4 the
      way the other BPMN itests do.
- [x] 1.6 Add the itest of design D3 in `src/itest/kotlin/nl/info/zac/itest/bpmn/`: 'Eigenschap' without brondatum
      (closed, no archiefactiedatum), 'Eigenschap' with a brondatum in the future (archiefactiedatum = brondatum +
      bewaartermijn), 'Eigenschap' with a brondatum before today (refused, zaak stays open), `PUT
      /rest/zaken/zaak/{uuid}/brondatum` as recordmanager on the zaak without brondatum (archiefactiedatum set,
      resultaat unchanged, `canBrondatumZetten` false afterwards), and 'Afgehandeld' (archiefactiedatum = einddatum +
      bewaartermijn). Verify with `./gradlew itest` (see the itest notes: `JAVA_HOME` to the Gradle JDK, `unset
      NODE_ENV`, no leftover Gradle processes).
- [x] 1.7 In `zaak-view-menu.builder.spec.ts`, add specs that a closed zaak with `isProcesGestuurd: true`,
      `rechten.canBrondatumZetten: true` and afleidingswijze 'eigenschap' gets the 'actie.zaak.brondatum-zetten' item,
      and does not get it when `canBrondatumZetten` is false. Verify with
      `npm test -- --test-match "**/zaak-view-menu.builder.spec.ts"` in `src/main/app` (after `unset NODE_ENV`).
- [x] 1.8 Run `./gradlew spotlessApply detektApply detekt` and `./gradlew test --tests "nl.info.client.zgw.shared.ZgwApiServiceTest"`
      and confirm both pass.

## Workflow follow-up

- Night Shift opens the OpenSpec pull request first and the archive pull request last.
