# Tasks

One pull request (design D7), with the footer `Solves PZ-XXX` of the story that design.md, Open Questions, names.
Before each commit, run `./gradlew spotlessApply detektApply` and fix what `./gradlew detekt` reports. Follow
`.claude/rules/kotlin.md`, `kotlin-tests.md`, `angular.md` and `angular-specs.md`. Use the `zac-*` form components in
the admin screen, and Testing Library with accessible names in the specs.

## 1. Backend: the list keeps templates of the same kind

- [x] 1.1 In `ZaaktypeConfiguration.setMailtemplateKoppelingen`, merge with the key `it.mailTemplate?.id` (design D2).
      Add scenarios to the Kotest of `ZaaktypeConfiguration` (or of `RestZaaktypeConfigurationConverter`, where the
      existing koppelingen scenarios are): two templates of the same mail kind are both kept, a template named twice
      is stored once, and a template left out of the payload is removed. Verify with
      `./gradlew test --tests "<the changed test class>"`.
- [x] 1.2 Check that `MailTemplateServiceTest` covers the delete rule (design D6). It does: its scenario "a mail
      template that a zaaktype configuration links" mocks `MailTemplateKoppelingenService`, which does not look at
      the mail kind, so a second unit scenario would repeat it. The itest of 2.3 covers a template that is one of two
      of the same kind in a BPMN configuration.

## 2. Backend: the mail templates of the zaaktype of a zaak

- [x] 2.1 In `MailtemplateRestService`, add `GET /rest/mailtemplates?zaakUUID=` (design D4): read the zaak, assert that
      the user may read it, and return the templates of the koppelingen of its zaaktype configuration ordered by
      `mailTemplateNaam`, or an empty list. Give `findMailtemplate` the same order before it takes the first template
      of a kind. Add `MailtemplateRestServiceTest` scenarios for the order, the empty list, the refused read, and the
      stable first template of a kind. Verify with
      `./gradlew test --tests "nl.info.zac.app.mailtemplate.MailtemplateRestServiceTest"`.
- [x] 2.2 Run `./gradlew generateOpenApiSpec` and regenerate the frontend types. Verify that
      `src/main/app/src/generated/` has the new GET, and check with `git grep -n "mailtemplates" scripts/test-data`
      that no test data script calls a changed path.
- [ ] 2.3 Add an itest next to the existing mail template or zaaktype configuration itests: save a BPMN zaaktype
      configuration with two mail templates of the same kind, read them back through the configuration and through
      `GET /rest/mailtemplates?zaakUUID=` for a zaak of that zaaktype, and get a 400 on the delete of one of them.
      Verify with `./gradlew itest --tests "<the changed itest class>"` (set `JAVA_HOME` to the Gradle JDK 25, unset
      `NODE_ENV`, run under `caffeinate`).

## 3. Frontend: the free list in the mail step of a BPMN zaaktype

- [x] 3.1 In `mail-form.ts`, add `mailtemplates: FormArray<FormControl<RestMailtemplate>>` to `MailForm`, filled with
      every stored koppeling, and make `toMailtemplateKoppelingen` return the entries of the enabled control (design
      D3). In `applyProcessDefinition` in `zaaktype-configuration-form.ts`, enable `mailtemplateKoppelingen` for CMMN
      and `mailtemplates` for BPMN. Verify with `zaaktype-configuration-form.spec.ts`: for BPMN the list is enabled,
      the record is disabled and the payload has every list entry, also two of the same kind; for CMMN the payload is
      as before.
- [x] 3.2 In `parameters-step-mail.component`, show the accordion only when `mailtemplateKoppelingen` is enabled, and
      add the list card for BPMN: a table with the name, the mail kind and a remove button, and an add button with a
      menu of the koppelbare templates that are not in the list. Add the i18n keys to `nl.json` and `en.json`.
      Verify with `parameters-step-mail.component.spec.ts`: a BPMN zaaktype shows the list and no accordion, the add
      control leaves out the templates in the list, add and remove change the list, an empty list is valid, and a
      CMMN zaaktype shows the accordion and no list. Run
      `npm test -- --test-match "**/parameters-step-mail.component.spec.ts"` in `src/main/app`.
- [x] 3.3 In `parameters-edit.component.spec.ts`, add: a BPMN configuration with two templates of the same kind shows
      both and sends both on save. Verify with `npm test -- --test-match "**/admin/parameters-edit/**/*.spec.ts"`.

## 4. Frontend: the template dropdown in the mail dialog

- [x] 4.1 Add the D4 read to `mailtemplate.service.ts`, to `shared/http/read-policy.ts` and to the invalidation and
      screen event maps next to `/rest/mailtemplates/{mailtemplateEnum}/{zaakUUID}`. Verify with the specs of those
      maps (`npm test -- --test-match "**/shared/http/*.spec.ts"`).
- [x] 4.2 In `mail-create.component`, run the query only for a zaak with `isProcesGestuurd`, show the optional
      "Mailtemplate" `zac-select` when it returns at least one template, show the start template as chosen when it is
      in the list, and patch the subject, body and variables on a choice (design D5). Add the i18n keys. Verify with
      `mail-create.component.spec.ts`, one scenario for each scenario of `specs/zaak-mail-template-choice/spec.md`,
      and with `npx ngc -p tsconfig.app.json --noEmit` and `npm run lint` in `src/main/app`.

## 5. Documentation and integration

- [x] 5.1 In `docs/manuals/bpmn-guide/README.md`, add a section on mail templates of a BPMN zaaktype: the beheerder
      puts shared templates in the list of the zaaktype, the behandelaar chooses one in 'E-mail versturen',
      `SendEmailDelegate` chooses one by name from all mail templates, and a template in a list cannot be deleted, so
      add the templates that the process names to the list. Verify that the section names the field `template` as
      the delegate section does.
- [x] 5.2 Run `./gradlew spotlessApply detektApply`, `./gradlew detekt`, `./gradlew test` for the changed packages and
      the frontend specs of groups 3 and 4. All pass.
- [ ] 5.3 On a local kind stack, in the admin screen add two templates of the same kind to a BPMN zaaktype, check
      that the mail template admin page disables their delete buttons, open 'E-mail versturen' on a zaak of that
      zaaktype and choose each template, and send one mail. Check that a CMMN zaaktype and zaak look as before.

## Workflow follow-up

- On archive, update the requirement "The mail step shows the settings that the process definition has use for" of
  the open change `unify-zaaktype-configuration-frontend` if it is still unarchived (design, Risks).
- Release note: the mail step of a BPMN zaaktype now has a free list of mail templates, and 'E-mail versturen' on a
  BPMN zaak offers them.
