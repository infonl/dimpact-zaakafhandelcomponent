# Tasks

POC on branch `feature/PZ-13783-bpmn-editor-poc`. The user does all git. Follow `.claude/rules/angular.md` and
`angular-specs.md`. Every new file gets the SPDX header with `2026 INFO.nl`.

## 1. Dependency

- [x] 1.1 Add `bpmn-js` `18.33.1` (exact) to `src/main/app/package.json` and install with `npm install --ignore-scripts`.
      Add nothing else unless bpmn-js needs it, pinned exactly as well.

## 2. Flowable descriptor

- [x] 2.1 Write `admin/bpmn-modeler-poc/flowable.json` for the `flowable:` items of the itest models (design D2). No `design:`
      descriptor.

## 3. Angular page

- [x] 3.1 Add the lazy route `bpmn-modeler-poc` in `admin.routes.ts` next to `bpmn-procesdefinities`, and a menu item
      'BPMN modeler (POC)' in `AdminComponent.setupMenu` (design D1).
- [x] 3.2 Make the standalone `BpmnModelerPocComponent` that loads bpmn-js with a dynamic `import()` and the bpmn-js CSS only
      for this page (design D1).
- [x] 3.3 Add the properties panel for service tasks and user tasks, writing through `modeling` (design D3).
- [x] 3.4 Add 'Procesdefinitie importeren' and 'Procesdefinitie exporteren'; keep the original file name; toolbar and panel beside the canvas, never over it, so the bpmn.io logo stays visible (design D4).
- [x] 3.5 Disable what Flowable 8 does not support in the replace menu, hide the group in the palette and remove the
      script task; list these elements when a model contains them (design D6).
- [x] 3.6 Add 'Nieuw model', the confirm dialog before a model with unsaved changes is replaced, and the drag handle for the panel width (design D4).
- [x] 3.7 Add the panel for a sequence flow out of an exclusive gateway or a task: name, condition expression and default flow (design D3). Check by hand with a Flowable Design model that has conditions and a default flow, such as `aanvraagGebiedsverbod.bpmn`.
- [x] 3.8 List and mark in red a branch of an exclusive gateway without a condition that is not the default flow, a check that `BpmnModelValidator` does not do (design D6). Check by hand: move the default in `aanvraagGebiedsverbod.bpmn` to another branch.
- [x] 3.9 Before exporting a model with errors (parts that ZAC does not support or gateway branches without a condition), ask in the standard confirm dialog with the number of errors whether to export anyway (design D4).
- [x] 3.10 Ask in the same confirm dialog before the user leaves the page with unsaved changes: an inline `canDeactivate` guard on the route, and `beforeunload` for a refresh or closing the tab (design D4). No component spec: the page is experimental.

## 4. Smoke check

- [x] 4.1 Add the round-trip spec for `itProcessDefinition.bpmn` (design D5).
- [x] 4.2 Add the `itProcessDefinition.bpmn` of `main` as `bpmn-modeler-test/itProcessDefinition.flowable-design.bpmn`, let the spec round-trip that Flowable Design export, and check that the itest model saved by the modeler has the same `flowable:` and `design:` data (design D5).
- [x] 4.3 Save `src/itest/resources/bpmn/itProcessDefinition.bpmn` with the modeler and let the integration tests run on it (design D5): green in the pipeline.

## 5. Verification

- [ ] 5.1 `npx tsc --project .` in `src/main/app` gives no errors; IDE diagnostics of every changed file are clean. Open: the non-spec files are clean, `flowable.spec.ts` has 3 errors (`node:fs`, `node:path`, `__dirname`), the same kind as in existing specs.
- [x] 5.2 `npm run lint` is clean for the changed files.
- [x] 5.3 `ng test --test-path-patterns=<smoke spec>` is green (outside the sandbox).
- [x] 5.4 `ng build` with a separate `--output-path` shows bpmn-js in its own lazy chunk, not in the main bundle.
- [x] 5.5 Manual round trip with the user: as beheerder open `itProcessDefinition.bpmn`, change a field value, download,
      upload it on 'BPMN Procesdefinities', start a zaak with that process and see that it runs. Task 4.3 already proves an unedited round trip through the REST upload; this task adds an edited value and the upload screen. Done 2026-12-15: `itProcessDefinition.bpmn` changed and saved in the modeler, uploaded, and a zaak with that process was handled to the end.

## 6. Copilot review

- [x] 6.1 'Nieuw model' starts an executable process with its own id, so Flowable deploys it (`new-diagram.ts`).
- [x] 6.2 Save marks only the edits in the written file as saved.
- [x] 6.3 Declare `flowable:taskListener`, and the `field` children of both listeners, in `flowable.json`.
- [x] 6.4 A panel write that changes nothing adds no command, so Undo never undoes nothing.
- [x] 6.5 The smoke spec compares all `flowable:` data and round-trips a model with task and execution listeners.
- [x] 6.6 List every part that `BpmnModelValidator` rejects, except unknown delegate class names, expressions and multi-instance handlers (`zac-restrictions.ts`, design D6).
- [x] 6.7 Offer only those elements in the palette, the replace menu and the context pad (design D6).

## 7. Before merging

- [ ] 7.1 Decide whether this branch is merged into `main`. If it is: remove or hide the menu item 'BPMN modeler (POC)' and add the bpmn-js ADR in the same pull request (design, Risks).
