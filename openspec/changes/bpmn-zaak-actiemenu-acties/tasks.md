# Tasks

Code PR (design D5) on branch `feature/PZ-13634-enable-action-menu-for-BPMN`, based on the OpenSpec branch
`feature/PZ-13634-enable-action-menu-for-BPMN-openspec`, footer `Solves PZ-12569`. Build on the local start
(`stash@{0}` on that branch: menu builder and `mail-create`). Before each commit, run `./gradlew spotlessApply
detektApply` and fix what `./gradlew detekt` reports. Follow `.claude/rules/kotlin.md`, `kotlin-tests.md`,
`angular.md` and `angular-specs.md`.

## 1. Backend: record a confirmation that a BPMN process sends

- [ ] 1.1 In `SendConfirmationEmailDelegate.execute`, after `mailService.sendMail`, set
      `VAR_ONTVANGSTBEVESTIGING_VERSTUURD` to `true` on the `execution` (design D4). Leave the early return without an
      email address unchanged. Verify with `./gradlew compileKotlin`.
- [ ] 1.2 Extend `src/test/kotlin/nl/info/zac/flowable/bpmn/delegate/SendConfirmationEmailDelegateTest.kt` with
      given/when/then scenarios: after sending, the variable is set on the execution; without an email address it is
      not set. Verify with
      `./gradlew test --tests "nl.info.zac.flowable.bpmn.delegate.SendConfirmationEmailDelegateTest"`.
- [ ] 1.3 Extend `src/itest/kotlin/nl/info/zac/itest/bpmn/BpmnSendConfirmationEmailRestServiceTest.kt`: after the process
      sent the confirmation, the zaak has `isOntvangstbevestigingVerstuurd` = `true`. Verify with
      `./gradlew itest --tests "nl.info.zac.itest.bpmn.BpmnSendConfirmationEmailRestServiceTest"`.

## 2. Frontend: action menu

- [ ] 2.1 Keep the local start in `zaak-view-menu.builder.ts` (design D1): no `!zaak.isProcesGestuurd` in the
      conditions of 'Bevestiging versturen', 'E-mail versturen' and 'Besluit vastleggen'.
- [ ] 2.2 Update `zaak-view-menu.builder.spec.ts` and `zaak-view.component.menu.spec.ts`: replace the scenarios that
      expect these actions to be hidden for `isProcesGestuurd: true` with the scenarios of the spec: a BPMN zaak shows
      'Bevestiging versturen' until the confirmation was sent, shows 'E-mail versturen' with the right to send email,
      and shows 'Besluit vastleggen' only with a besluittype and outside the intake phase. Keep the CMMN scenarios.
      Verify with `npm run test -- zaak-view` in `src/main/app`.

## 3. Frontend: template choice in the mail dialog

- [ ] 3.1 In `mail-create.component.ts` (design D2, D3): fill the options of the `sjablonen` control from
      `zaak().zaaktype.zaakafhandelparameters?.mailtemplateKoppelingen`, mapped to their `mailtemplate` and kept only
      for `ZAAK_ALGEMEEN`, `ZAAK_ONTVANKELIJK`, `ZAAK_NIET_ONTVANKELIJK` and `ZAAK_AFGEHANDELD`. Remove
      `Validators.required`, disable the control for a CMMN zaak, and on a change patch `onderwerp` and `body` and set
      `variabelen`. Remove the `MailtemplateBeheerService` injection and import, the commented-out code and the stray
      whitespace of the local start, and the `UtilService` import if nothing uses it anymore.
- [ ] 3.2 In `mail-create.component.html`, show the select by `mailTemplateNaam` with the translated label `sjabloon`,
      formatted like the other fields. Add the key to `src/main/app/src/assets/i18n/nl.json` ('Sjabloon') and `en.json`
      ('Template').
- [ ] 3.3 Extend `mail-create.component.spec.ts` (Testing Library, accessible names): a BPMN zaak shows the 'Sjabloon'
      choice with the linked zaak templates and without a linked task template; choosing one replaces the subject and
      the body; a BPMN zaaktype without koppelingen can still send; a CMMN zaak shows no 'Sjabloon' choice and can
      still send. Verify with `npm run test -- mail-create` in `src/main/app`.

## 4. Check

- [ ] 4.1 In `src/main/app`, run `npx ngc -p tsconfig.app.json --noEmit` and `npm run lint`. Run
      `./gradlew spotlessApply detektApply`, `./gradlew detekt` and the unit test of 1.2. Run
      `openspec validate bpmn-zaak-actiemenu-acties --strict`. All pass.
- [ ] 4.2 Test in the local kind stack with a BPMN zaaktype that has zaakafzenders, koppelingen and a besluittype in
      ZAPS, bound to the test process (design, Testing). Create a zaak with initiator Hendrika Janse (BSN 999993896):
      the confirmation arrives in Greenmail and 'Bevestiging versturen' is not in the menu; 'E-mail versturen' offers
      the linked zaak templates; 'Besluit vastleggen' is there outside the intake phase. Finish the process and check
      that the zaak shows no indicatie 'Ontvangstbevestiging niet verstuurd'. Check that a CMMN zaak behaves as before.
- [ ] 4.3 Test together with the user: a BPMN process without a wait state and the ZAPS confirmation enabled (design,
      Risks). If the zaak shows the indicatie after the confirmation was sent, create a separate task or bug; it is
      not fixed in this story.
- [ ] 4.4 Add the release note to the PR description: zaken whose process sent a confirmation before this release
      still show the indicatie 'Ontvangstbevestiging niet verstuurd' once their process has ended.

## Workflow follow-up

- Later substory: let a beheerder switch these actions on or off per zaaktype.
