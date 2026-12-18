## Why

ZAC runs BPMN processes on the embedded Flowable 8.0.0 engine. A beheerder uploads `.bpmn` files on the admin screen
'BPMN Procesdefinities'. Flowable Design, the editor used so far to make these files, can no longer save models
(PZ-13783). A spike chose an editor based on bpmn-js (bpmn.io), built into the ZAC Angular admin. This POC proves that
approach before iteration 1 is built.

## What Changes

- A new admin page 'BPMN-modeler (POC)' (`/admin/bpmn-modeler-poc`) with the bpmn-js modeler, next to 'BPMN Procesdefinities' in
  the admin menu. The feature flag `FEATURE_FLAG_BPMN_MODELER` (ADR-0038) shows the menu item and opens the route; while it is off, the page cannot be found and its URL leads to the admin start page.
- A simple properties panel next to the canvas with free text inputs: for a service task the delegate class and the delegate fields (name, string or expression), with add and remove; for a user task assignee, candidate groups, form key and due date; for a sequence flow out of an exclusive or inclusive gateway or a task the name, the condition expression and whether it is the default flow.
- A toolbar above the canvas with the file name, a 'Procesdefinitie importeren' button that opens a local `.bpmn` file, a 'Nieuw model' button that starts an empty executable model with its own process id, and a 'Procesdefinitie exporteren' button that opens the 'Save as' dialog of the browser with the name the file was opened with; browsers without that dialog download the file under that name.
- Before 'Procesdefinitie importeren' or 'Nieuw model' replaces a model with unsaved changes, or the user leaves the page with unsaved changes, a dialog asks to continue without saving. A browser refresh or closing the tab shows the warning of the browser itself.
- The panel can be made wider or narrower with a drag handle between canvas and panel.
- The palette, the replace menu and the context pad offer only the elements that the ZAC upload accepts (`BpmnModelValidator`). When an opened model contains other parts, such as a manual task, a complex gateway or a service task with a delegate expression, the editor lists them with the reason; the panel has no input for a delegate expression.
- Uploading stays on the existing 'BPMN Procesdefinities' screen.
- One smoke spec that proves the round trip of all `flowable:` and `design:` data, on a model as Flowable Design exported it and on a model with task and execution listeners, a spec for the template of 'Nieuw model', a spec for the ZAC restrictions, a spec for reading the condition and the default flow of a sequence flow, a spec for the tracking of unsaved changes, and a spec for listing the elements of a model.
- The itest model `itProcessDefinition.bpmn` is saved with the modeler, so the integration tests prove that Flowable runs the modeler's output; the Flowable Design export moves next to the smoke spec.

The POC must prove:
1. bpmn-js runs inside the ZAC Angular app as a separately loaded (lazy) chunk.
2. Existing ZAC models open with their delegates and fields visible in the panel.
3. After saving, `flowable:` and `design:` data is preserved (round trip). Formatting changes are allowed.
4. An edited model is accepted by the ZAC upload and a zaak runs through it correctly.

## Capabilities

### New Capabilities

None. This is a throwaway spike: it changes no capability spec, so the change has no `specs/` folder.

### Modified Capabilities

None.

## Impact

- Frontend: new dependency `bpmn-js` `18.33.1` (exact), a new standalone component under `admin/bpmn-modeler-poc/`, a new
  lazy route with a `canMatch` guard on the feature flag and a `canDeactivate` guard in `admin.routes.ts`, and a menu item in `admin/admin/admin.component.ts` that shows only while the flag is on.
- Frontend tests: `jest.config.js` lets Jest transform the ESM packages `bpmn-moddle`, `moddle`, `moddle-xml`, `saxen` and `min-dash`, and `bpmn-moddle.d.ts` declares the part of the `bpmn-moddle` API the smoke spec uses.
- The code imports `bpmn-moddle` (smoke spec) and `diagram-js` (types) directly, so `package.json` declares both, exact, at the versions that `bpmn-js` brings (`10.4.0` and `15.30.1`).
- `admin/bpmn-modeler-poc/bpmn-modeler-test/flowable-unsupported-elements.bpmn` is a model for the manual check of the unsupported elements; no code reads it.
- Backend: no code change. No new REST endpoint, no database, policy or test data script change. Only the itest resource `src/itest/resources/bpmn/itProcessDefinition.bpmn` changes (formatting and order, same data).
- i18n only for the page title: the key `title.bpmn-modeler-poc` in `nl.json` and `en.json`, used by the route, the menu item and the page, as on the other admin pages. All other UI text is Dutch and written directly in the template.
- Not built: tests other than the smoke spec, the template spec, the restrictions spec, the sequence flow spec, the change tracker spec and the model elements spec, ZAC data in drop-downs, comboboxes, validation against ZAC data (delegate classes, forms, groups), and an ADR. The bpmn-js ADR comes with iteration 1.
- Open decision: whether this branch is merged into `main`. If it is, the feature flag keeps the page hidden where it is off, and CLAUDE.md asks for the bpmn-js ADR in the same pull request.
