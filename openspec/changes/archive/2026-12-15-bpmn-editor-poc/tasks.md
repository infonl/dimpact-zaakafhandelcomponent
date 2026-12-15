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
- [ ] 3.3 Add the properties panel for service tasks and user tasks, writing through `modeling` (design D3).
- [ ] 3.4 Add 'Bestand openen' and 'Bestand opslaan'; keep the original file name; panel and buttons beside the canvas, never over it, so the
      bpmn.io logo stays visible (design D4).

- [ ] 3.5 Disable what Flowable 8 does not support in the replace menu, hide the group in the palette and remove the
      script task; list these elements when a model contains them (design D6).

## 4. Smoke check

- [ ] 4.1 Add the round-trip spec for `itProcessDefinition.bpmn` (design D5).

## 5. Verification

- [ ] 5.1 `npx tsc --project .` in `src/main/app` gives no errors; IDE diagnostics of every changed file are clean.
- [x] 5.2 `npm run lint` is clean for the changed files.
- [ ] 5.3 `ng test --test-path-patterns=<smoke spec>` is green (outside the sandbox).
- [x] 5.4 `ng build` with a separate `--output-path` shows bpmn-js in its own lazy chunk, not in the main bundle.
- [ ] 5.5 Manual round trip with the user: as beheerder open `itProcessDefinition.bpmn`, change a field value, download,
      upload it on 'BPMN Procesdefinities', start a zaak with that process and see that it runs.
