# Tasks

One pull request. Follow `.claude/rules/angular.md` and `angular-specs.md`.

## 1. Frontend: no mailtemplate koppelingen for BPMN

- [x] 1.1 In `applyProcessDefinition`, enable `mail.controls.mailtemplateKoppelingen` only for a CMMN case definition
      (design D1). Update `zaaktype-configuration-form.spec.ts`.
- [x] 1.2 In `toMailtemplateKoppelingen`, return an empty list when the mail group is in use and the koppelingen are
      not (design D2). Cover it in `zaaktype-configuration-form.spec.ts` and `parameters-edit.component.spec.ts`.
- [x] 1.3 In the mail step, show the templates card only when the koppelingen are enabled. Update
      `parameters-step-mail.component.spec.ts`.
- [x] 1.4 Verify with `npm test -- --test-match "**/admin/parameters-edit/**/*.spec.ts"`,
      `npx ngc -p tsconfig.app.json --noEmit` and `npm run lint`.

## 2. Check in the running application

- [ ] 2.1 On a local stack, open the configuration of a BPMN zaaktype and of a CMMN zaaktype, and check the mail step
      of both. Save a BPMN configuration that has a koppeling and check that the koppeling is gone.
