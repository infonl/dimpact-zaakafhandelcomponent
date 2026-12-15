## Why

ZAC runs BPMN processes on the embedded Flowable 8.0.0 engine. A beheerder uploads `.bpmn` files on the admin screen
'BPMN Procesdefinities'. Flowable Design, the editor used so far to make these files, can no longer save models
(PZ-13783). A spike chose an editor based on bpmn-js (bpmn.io), built into the ZAC Angular admin. This POC proves that
approach before iteration 1 is built.

## What Changes

- A new admin page 'BPMN modeler (POC)' (`/admin/bpmn-modeler-poc`) with the bpmn-js modeler, next to 'BPMN Procesdefinities' in
  the admin menu.
- A simple properties panel next to the canvas with free text inputs: for a service task the delegate class and the
  delegate fields (name, string or expression), with add and remove; for a user task the fields that existing ZAC
  models use (assignee, candidate groups, form key).
- An 'Bestand openen' button that opens a local `.bpmn` file, and an 'Bestand opslaan' button that saves the edited model as `.bpmn`
  under its original file name.
- Uploading stays on the existing 'BPMN Procesdefinities' screen.
- One smoke spec that proves the round trip of `flowable:` and `design:` data.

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
  lazy route in `admin.routes.ts` and a menu item in `admin/admin/admin.component.ts`.
- Backend: no change. No new REST endpoint, no database, policy or test data script change.
- No i18n: all UI text is Dutch and written directly in the template; `nl.json` and `en.json` stay as they are.
- Not built: tests other than the smoke spec, ZAC data in drop-downs, comboboxes, validation while modelling, and an
  ADR. The bpmn-js ADR comes with iteration 1.
