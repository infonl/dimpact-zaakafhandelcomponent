# Tasks

Code PR (design D2) on branch `feature/PZ-13634-enable-action-menu-for-BPMN`, based on the OpenSpec branch
`feature/PZ-13634-enable-action-menu-for-BPMN-openspec`, footer `Solves PZ-13634`. Build on the local start
(`stash@{0}` on that branch: the menu builder only). Follow `.claude/rules/angular.md` and `angular-specs.md`.

## 1. Frontend: action menu

- [x] 1.1 Keep the local start in `zaak-view-menu.builder.ts` (design D1): no `!zaak.isProcesGestuurd` in the
      conditions of 'Bevestiging versturen', 'E-mail versturen' and 'Besluit vastleggen'. Leave `mail-create` as it is
      on `main`: the choice of mail template is not built (design, Non-Goals).
- [x] 1.2 Update `zaak-view-menu.builder.spec.ts` and `zaak-view.component.menu.spec.ts`: replace the scenarios that
      expect these actions to be hidden for `isProcesGestuurd: true` with the scenarios of the spec: a BPMN zaak shows
      'Bevestiging versturen' until the confirmation was sent, shows 'E-mail versturen' with the right to send email,
      and shows 'Besluit vastleggen' only with a besluittype and outside the intake phase. Keep the CMMN scenarios.
      Verify with `npm run test -- zaak-view` in `src/main/app`.

## 2. Check

- [x] 2.1 In `src/main/app`, run `npx ngc -p tsconfig.app.json --noEmit`, `npx ngc -p tsconfig.spec.json --noEmit`,
      ESLint (also `eslint.strict-specs.config.js` on the touched specs) and Prettier. Run
      `openspec validate bpmn-zaak-actiemenu-acties --strict`. All pass.
- [x] 2.2 Test in the local kind stack with a BPMN zaaktype that has zaakafzenders, an enabled automatic confirmation
      and a besluittype in ZAPS. Create a zaak from a productaanvraag: the confirmation arrives in Greenmail and
      'Bevestiging versturen' is not in the menu. Create a zaak by hand: 'Bevestiging versturen' is in the menu and
      disappears after sending; 'E-mail versturen' opens the mail dialog of a CMMN zaak; 'Besluit vastleggen' is there
      outside the intake phase. Check that a CMMN zaak behaves as before.
- [ ] 2.3 Test together with the user: a BPMN process without a wait state and the ZAPS confirmation enabled (design,
      Risks). If 'Bevestiging versturen' or the indicatie stays after the confirmation was sent, create a separate task
      or bug; it is not fixed in this story.

## Workflow follow-up

- Separate task: let `SendConfirmationEmailDelegate` record the confirmation it sends (design, Risks).
- Later substory: let a beheerder switch these actions on or off per zaaktype.
