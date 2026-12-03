# Tasks

One code layer (design D4): one pull request on branch `feature/PZ-12975-configuratie-mailgegevens-beschikbaar-maken-in`,
footer `Solves PZ-12975`. Before each commit, run `./gradlew spotlessApply detektApply` and fix what `./gradlew detekt`
reports. Log only typed `LogEvent`s through `ZacLogger`. Follow `.claude/rules/kotlin.md`, `kotlin-tests.md`,
`angular.md` and `angular-specs.md`.

## 1. Mail settings of a BPMN zaaktype

- [ ] 1.1 Backend (design D2): in `ProductaanvraagBpmnService.createAndStartZaak`, inject `ProductaanvraagEmailService`,
      keep the result of `setUpZaakFromProductaanvraag`, and after `zaakProcessService.start` and
      `productaanvraagClaimRepository.markDone` call `sendConfirmationOfReceiptEmailFromProductaanvraag` with its
      `betrokkene` and `klantcontactContactDetails?.contactDetails?.emailAddress`, as `ProductaanvraagCmmnService`
      does. Update the comments in both services that say only CMMN sends the confirmation. Verify with
      `./gradlew compileKotlin`.
- [ ] 1.2 Extend `ProductaanvraagBpmnServiceTest` with given/when/then scenarios: the confirmation service is called
      with the initiator and the productaanvraag-specific email address, after `start` and `markDone` (use
      `verifyOrder`), and it is not called when `start` fails. Verify with
      `./gradlew test --tests "nl.info.zac.productaanvraag.ProductaanvraagBpmnServiceTest"`.
- [ ] 1.3 Extend `NotificationProductaanvraagBpmnTest` (or add a BPMN itest next to it, in the way that
      `NotificationProductaanvraagCmmnTest` checks the sent confirmation): a BPMN zaaktype configuration with an
      enabled confirmation email sends one confirmation with the configured template and sender to the initiator.
      The zaak then reports the confirmation as sent. Check with `git grep -n -i "confirmation" src/itest` that no
      itest still asserts that a BPMN productaanvraag sends no confirmation. Verify with
      `./gradlew itest --tests "<the changed itest classes>"` (unset `NODE_ENV`, set `JAVA_HOME` to the Gradle JDK 25).
- [ ] 1.4 Frontend (design D1): in `applyProcessDefinition` in
      `src/main/app/src/app/admin/parameters-edit/zaaktype-configuration-form.ts`, remove the `[mail, isCmmn]` and
      `[mail.controls.automaticEmailConfirmation, isCmmn]` entries and their comments. Enable the `mail` group for
      every bound process definition, and keep `intakeMail`/`afrondenMail` tied to CMMN and their user event
      listener. Keep the order "group before its controls". Verify with `zaaktype-configuration-form.spec.ts`: for
      BPMN, `mail` and `automaticEmailConfirmation` are enabled, and `intakeMail` and `afrondenMail` are disabled.
      Without a process definition, `mail` stays disabled.
- [ ] 1.5 In `parameters-step-mail.component.html`, remove the `@else` branch with the
      `gegevens.mail.ontvangstbevestiging.door-proces` panel. Remove that key from `src/main/app/src/assets/i18n/nl.json`
      and `en.json`, and drop the code in `parameters-step-mail.component.ts` that only that branch used. Update
      `parameters-step-mail.component.spec.ts` (Testing Library, accessible names): a BPMN zaaktype shows the
      zaakafzenders, the mailtemplate koppelingen and the "Automatische ontvangstbevestiging" toggle, and no intake
      or afronden mail options. Enabling the toggle without a template or a sender makes the step invalid. Verify
      with `npm test -- --test-match "**/parameters-step-mail.component.spec.ts"` in `src/main/app`.
- [ ] 1.6 In `parameters-edit.component.spec.ts`, add `gegevens.mail` back to `bpmnProcessDefinitionSteps`. Replace the
      #7608 scenarios ("a BPMN zaaktype without a default zaakafzender can be saved") with this change's scenarios:
      a BPMN configuration without a default zaakafzender marks the mail step as invalid and cannot be saved, and a
      BPMN configuration with mail settings sends them on save. Verify with
      `npm test -- --test-match "**/admin/parameters-edit/**/*.spec.ts"`, and with `npx ngc -p tsconfig.app.json
      --noEmit` and `npm run lint` in `src/main/app`.
- [ ] 1.7 Docs: in `docs/solution-architecture/productRequestSupport.md`, describe that ZAC also sends the
      confirmation for BPMN (sequence diagram and the step list "BPMN: … set claim to DONE → send confirmation
      email"). In `docs/manuals/bpmn-guide/README.md` at `SendConfirmationEmailDelegate`, explain design D3: use the
      ZAPS toggle for a plain confirmation, and the delegate only when the process controls the moment. Do not use
      both for one zaaktype.
- [ ] 1.8 Run `./gradlew spotlessApply detektApply`, `./gradlew detekt` and
      `./gradlew test --tests "nl.info.zac.productaanvraag.*"`. All pass. Run the frontend specs of 1.4–1.6 once more.

## Workflow follow-up

- On archive, update the admin-screen requirement "The mail step shows the settings that the process definition has
  use for" of the open change `unify-zaaktype-configuration-frontend` if it is still unarchived (design, Risks).
- Release note: BPMN zaaktypes whose stored confirmation email is enabled now get the confirmation from ZAC; check
  BPMN zaaktypes that also have a confirmation task in their process.
