## Context

See proposal.md for the motivation. The current state on `main`:

- **The upload screen.** `admin/bpmn-process-definitions/` uploads a `.bpmn` file to `bpmn-process-definitions`
  (`BpmnProcessDefinitionRestService`). The route `bpmn-procesdefinities` in `admin/admin.routes.ts` is lazy and has no
  route guard; no admin route has one. Access to the admin is limited by the toolbar link and by the backend rights.
- **The admin menu** is built in `AdminComponent.setupMenu` (`admin/admin/admin.component.ts`), which every admin page
  extends.
- **The models.** The models in `src/itest/resources/bpmn/**/*.bpmn` were exported by Flowable Design 2026.1.1. This change replaces `itProcessDefinition.bpmn` with a file saved by the modeler and keeps the Flowable Design export next to the smoke spec (D5). They use these `flowable:` items:
  - attributes: `class` (service task), `assignee`, `candidateGroups`, `formKey`, `formFieldValidation` (user task),
    `initiator`, `formFieldValidation` (start event), `candidateStarterGroups` (process), and `sourceDockerX/Y`,
    `targetDockerX/Y` on `bpmndi:BPMNEdge`;
  - extension elements: `field` with a `name` attribute and a `string` or `expression` child, `executionListener`
    (`event`, `expression`), and the Flowable Design elements `static-form-key`, `task-candidates-type`,
    `candidates-type` and `work-form-field-validation`, each with a text body.
  - `design:` items: the attribute `design:palette` on `definitions` and the extension elements `stencilid`,
    `stencilsuperid`, `creationdate`, `modificationdate` and `display_ref_in_diagram`.

## Goals / Non-Goals

**Goals:** prove items 1-4 of the proposal with as little code as possible.

**Non-Goals:** tests other than the smoke spec, the template spec, the restrictions spec, the sequence flow spec, the change tracker spec and the model elements spec, ZAC data in drop-downs, comboboxes, validation against ZAC data (delegate classes, forms, groups), uploading from the editor, i18n other than the page title, an ADR, any backend change.

## Decisions

### D1: bpmn-js in its own lazy chunk

The route `bpmn-modeler-poc` uses `loadComponent`, like the other admin routes. The component loads `bpmn-js/lib/Modeler`
with a dynamic `import()` in `ngAfterViewInit` (or an `afterNextRender`), so bpmn-js ends up in a chunk of its own and
not in the chunk of the component or in the main bundle. The bpmn-js CSS (`diagram-js.css`, `bpmn-js.css` and the
`bpmn-font` CSS) is imported from the component's own stylesheet, so it is loaded only with this page. `ng build`
proves the split.

### D2: A minimal Flowable moddle descriptor, no `design:` descriptor

`admin/bpmn-modeler-poc/flowable.json` has prefix `flowable` and URI `http://flowable.org/bpmn` and covers the items listed
under Context, plus what the 13 models in the `zaakafhandelcomponent-configuratie` repository add: the attributes
`delegateExpression` (service task) and `dueDate` (user task), and the Flowable Design elements `is-default-flow` and
`element-name`. It covers the attributes as extensions of the BPMN model types that carry them, `Field` (the attribute `name` and the child elements `string` and `expression`, both plain `String` properties), `ExecutionListener` and `TaskListener` (with their `field` children), `EventListener`, and the six Flowable Design elements as types with a body. They must be declared: moddle drops an unknown element in a namespace it knows, so registering the
`flowable` package without them would lose data. The descriptor is passed as `moddleExtensions: { flowable }`.

The `flowable:sourceDockerX/Y` and `targetDockerX/Y` attributes of `bpmndi:BPMNEdge` and `flowable:rotation` of
`bpmndi:BPMNLabel` are not declared: a type that extends a `bpmndi:` type from a package with `tagAlias: lowerCase`
makes moddle write the edge as `<bpmndi:bPMNEdge>`, which Flowable does not read. Undeclared, moddle keeps them as
generic attributes, and the panel hides their import warnings. The extension types have names of
their own (`ServiceTaskAttributes` and so on), not the names of the BPMN types they extend.

moddle does not write `typeLanguage` and `expressionLanguage` on `definitions` when they have the BPMN default value,
as in all ZAC models. Flowable does not read them, so this loses nothing.

There is no `design:` descriptor: moddle keeps attributes and elements of an unknown namespace as generic elements and
writes them back unchanged. The smoke spec (D5) proves this for both namespaces. Flowable Design keeps a copy of the text of a text annotation in `design:text`; bpmn-js edits only `<text>`, so after an edit in this editor the copy keeps the old text. The upload skips both (PZ-13820); only Flowable Design would show the old text.

### D3: A free text properties panel that writes through `modeling`

The panel listens to `selection.changed`, `commandStack.changed` and `import.done`. For a `bpmn:ServiceTask` it shows `flowable:class`
and the `flowable:field` list (name, a string/expression choice and the value), with add and remove. For a `bpmn:UserTask`
it shows `flowable:assignee`, `flowable:candidateGroups`, `flowable:formKey` and
`flowable:dueDate`. For a `bpmn:SequenceFlow` out of a `bpmn:ExclusiveGateway`, a `bpmn:InclusiveGateway` or out of a task it shows the name, the condition expression
(the body of a `bpmn:FormalExpression`; an empty input removes `conditionExpression`) and a 'Default flow' checkbox that sets
or clears `default` on the gateway or the task. bpmn-js itself removes the condition when a flow becomes the default flow, and clears the
default when the default flow gets a condition, in the same undo step; Flowable ignores the condition of a default flow, so the
condition input is disabled while the flow is the default flow. Flowable Design and Flowable support a condition and a default flow
out of a task, and the upload accepts them, so the panel edits them as for a gateway branch; models of other organisations may use them. Flowable Design draws branches of a gateway on top of each other, so the header of a sequence flow names its route, source → target, by the names of the elements, and the flow id below it, as "Id: …". The panel lists the import warnings, except the 'unknown attribute' warnings of the edge attributes
of D2, which bpmn-moddle reports for every edge. Every change goes through the
`modeling` service (`updateProperties`, or `updateModdleProperties` for the `extensionElements`), so undo and redo keep
working. A text input writes its value on blur, so one edit is one undo step. 'Veld toevoegen' writes an empty field into the model at once. The panel does not touch the Flowable Design element `static-form-key`: Flowable reads the `formKey`
attribute, and the stale element is accepted for the POC (see Risks).

The component is standalone, uses `inject()` as `private readonly` fields, signals and `viewChild`, no getters, no
`any` and no hard-coded colours (only existing theme tokens). The page title is the i18n key `title.bpmn-modeler-poc`, as on the other admin pages; all other text is Dutch in the template.

### D4: The bpmn.io logo stays visible

The page starts with a bar that warns that the modeler is a proof of concept, not for processes in production. Below it a toolbar has the file name, with '• niet opgeslagen' while the model has unsaved changes, and the buttons 'Nieuw model', 'Procesdefinitie importeren' and 'Procesdefinitie exporteren'. Below the toolbar is a flex row: the canvas on the left, a drag handle that sets the width of the panel, and the panel in a column on the right. The panel stays at least 280px wide and leaves the canvas at least 300px, also when the window gets narrower. The page opens with an empty canvas and the hint 'Open een bestand of maak een nieuw model.'; its first edit makes it a new model, named as by 'Nieuw model'. Before 'Procesdefinitie importeren' or 'Nieuw model' replaces a model with unsaved changes, a confirm dialog asks to continue without saving. Leaving the page with unsaved changes asks the same: an inline `canDeactivate` guard on the route calls `canLeave()` of the component. A refresh, closing the tab or typing a URL shows the warning of the browser itself (`beforeunload`), because a browser allows no own dialog there. The title is in the bar above the page, as on the other pages. Nothing lies over the canvas, so the bpmn.io logo at the bottom right stays fully visible, as the bpmn.io licence asks; `.github/license-policy.yml` accepts bpmn-js on that condition. 'Procesdefinitie exporteren' is enabled as soon as a model is open, also without changes, so an opened file can be saved again unchanged. It calls `saveXML({ format: true })` and opens the 'Save as' dialog of the browser (`showSaveFilePicker`, through `shared/utils/save-file.ts`) with the name the file was opened with, so the user picks the folder. Browsers without that dialog download the file. When the card of D6 lists problems, 'Procesdefinitie exporteren' first opens the standard confirm dialog with the number of those problems: the upload may reject the model, or the process will not run as intended. 'Doorgaan met exporteren' saves the file anyway; 'Annuleren' saves nothing.

### D5: A smoke spec for the round trip

Besides the template spec of 'Nieuw model', the restrictions spec and the sequence flow spec, one Jest spec reads `admin/bpmn-modeler-poc/bpmn-modeler-test/itProcessDefinition.flowable-design.bpmn`, the `itProcessDefinition.bpmn` of `main` as Flowable Design exported it, imports it with `bpmn-moddle` and `flowable.json`, exports it again and checks that every `flowable:` and `design:` attribute and element is still present (POC item 3). A second model in the spec, with task and execution listeners and their fields, covers the listeners that ZAC allows but the itest model does not use. The source must be a Flowable Design export: a file the editor saved proves only that moddle output survives moddle.

The `itProcessDefinition.bpmn` in `src/itest/resources/bpmn/` is deliberately saved by this modeler. The integration tests deploy it and run zaken through its user tasks and its service tasks with field injection, so green integration tests prove that Flowable accepts and runs the modeler's output (POC item 4, for a model without edited data). The same spec checks that this file has the same `flowable:` and `design:` data as the Flowable Design export, in any order, which ties the two proofs together.

bpmn-moddle and its dependencies are ESM without a type
declaration for the main export, so `jest.config.js` lists `bpmn-moddle`, `moddle`, `moddle-xml`, `saxen` and
`min-dash` in `transformIgnorePatterns`, next to the ESM packages already there, and `bpmn-moddle.d.ts` declares the
part of the API that the spec uses.

### D6: Offer and accept only what ZAC runs

The upload of ZAC rejects every model with a part that `BpmnModelValidator` does not allow, and shows only 'Procesdefinitie bevat onderdelen die ZAC niet ondersteunt', without the parts. The editor therefore follows that allowlist, not what Flowable can run. `zac-restrictions.ts` is a diagram-js module, passed as `additionalModules`, that runs after the providers of bpmn-js:
- the replace menu offers only none start event, none and terminate end event, user task, service task, exclusive, inclusive and parallel gateway, and sequence, default and conditional flow;
- the palette keeps its tools and creates only start event, end event, exclusive gateway and task; intermediate event, sub-process, data object, data store, pool and group are gone;
- the context pad appends only end event, gateway, task and text annotation;
- the header of the replace menu has no loop toggles: Flowable does not run a standard loop, and the panel cannot give a multi-instance activity its collection.

Palette and context pad have no disabled state, so the editor removes these entries rather than disabling them, also in the replace menu, where a disabled entry for every BPMN type would bury the few that ZAC runs. A plain task stays in the palette and the context pad, because that is how bpmn-js starts a task; the replace menu then makes it a user task or a service task.

A model that already contains other parts still opens and saves unchanged. The list is built from every element of the model (`modelElementsOf`), not from the shapes on the canvas: bpmn-js leaves an element without a shape (DI) out of the diagram, such as a `dataObject`, but the upload checks it. A row of such an element has no edit pencil, and hovering or clicking it shows nothing on the canvas. The panel lists each problem in a card with a red border and the title 'N fouten in dit model'. Above the table the card says 'Model bevat N fouten. ZAC weigert dit model mogelijk bij het uploaden, of het proces werkt niet goed.'; it stays in view while the table scrolls. The table is a scrollable table with per row a small outlined red warning triangle, the name with the problem ('Script task: niet ondersteund door ZAC', or a model error as it is), and at the end the edit pencil of ZAC, only for an element that the properties card can edit (a service task, a user task, or a sequence flow out of an exclusive or inclusive gateway or a task). Hovering a row colours its element on the canvas in the selection blue of diagram-js, without selecting it. A click on the row keeps the selection, scrolls to the element and shows its properties card. The table uses the global `table-wrapper` of ZAC, so a row gets the hover colour of the other tables. The caret before the title (down when closed, up when open) collapses the table; it starts open for at most three parts, and opens or closes again only when the number of parts changes. The table follows every change. The properties of the selected element are in a card of their own below it. `zacViolationsOf` mirrors `BpmnModelValidator`: every flow element type other than those above, a start event with an event definition, an end event with one other than terminate, a service task without a delegate class (with a delegate expression, an expression or a `flowable:type`), a plain task, a condition with a language, an event listener, and an execution or task listener without a class or an expression. A group is listed as well, because Flowable drops it. The panel has no input for a delegate expression.

`modelErrorsOf` goes further than `BpmnModelValidator`, apart from `zacViolationsOf`, which keeps mirroring the backend: a branch of an exclusive gateway with more than one branch, without a condition (or with an empty one) and not the default flow, is listed as 'Tak van exclusive gateway zonder conditie'. A branch of an inclusive gateway without a condition is not an error, as Flowable then always takes it next to every branch whose condition holds, unless the gateway has a default flow: Flowable takes that default only when it takes no other branch, so the branch is listed as 'Tak van inclusive gateway zonder conditie naast een default flow'. A multi-instance activity without a collection or a cardinality ('Multi-instance zonder collection of cardinality') and a standard loop ('Loop: niet ondersteund door Flowable') are listed, because Flowable does not run them; a model can still contain them, although the replace menu no longer offers them. A field without a name ('Veld zonder naam') or without a value ("Veld '…' zonder waarde"), of a service task or a listener, is listed, because Flowable injects a field by its name, and 'Veld toevoegen' starts with an empty field. A flow out of a task with an empty condition, as 'Conditional flow' in the replace menu creates it, is listed as 'Conditional flow zonder conditie'. `problemsOf` combines both for the card. Flowable takes such a branch as true, so it wins over every branch after it, which happens for example when the default moves to another branch and the old default keeps no condition. The upload accepts this model; whether the backend should reject it as well is for iteration 1. The descriptor declares `eventListener`, so that a model keeps it on a round trip and the list can show it.

Not mirrored, and left to the upload: the check of delegate class names, which needs a list from the backend (iteration 1); the expression rules of `BpmnExpressionValidator`; the handlers and aggregations of a multi-instance activity; and the rule of at most one process. The loop toggles are removed by id from the header entries, which diagram-js passes as an object where its types declare an array.

### D7: The feature flag hides the whole POC

The menu item and the route follow `FEATURE_FLAG_BPMN_MODELER` (ADR-0038), read through `ConfiguratieService.readBpmnModelerEnabled()`. The admin menu shows 'BPMN-modeler (POC)' only while the flag is on. A `canMatch` guard on the route, not `canActivate`, so that while the flag is off the route does not match and its lazy chunk is never loaded; the URL then leads to the admin start page. The pull request that finishes the editor removes the flag (ADR-0038).

## Risks / Trade-offs

- [The panel edits `flowable:formKey` but not the Flowable Design element `flowable:static-form-key`, so the two can
  differ after an edit.] → Flowable runs on the attribute. Iteration 1 decides whether to keep, update or drop the
  Flowable Design elements.
- [`saveXML({ format: true })` reformats the file and moves the namespace declarations.] → Allowed: the round trip is
  about data, not formatting.
- [The descriptor covers only what the itest models use. A production model with other Flowable items can lose data.]
  → Throwaway POC; iteration 1 needs a full Flowable descriptor, checked against the production models.
- [Editing the fields of a service task rebuilds every `flowable:field` from the panel, so a field in attribute form (`stringValue="…"`, `expression="…"`) and other unknown attributes on a field are lost.] → No ZAC model uses them; iteration 1 keeps the existing field objects.
- [moddle drops a reference that it cannot resolve, so a `loopDataInputRef` that names a process variable, as Flowable reads it, is gone after a save.] → The panel lists such an activity as 'Multi-instance zonder collection of cardinality', so the user sees it before exporting. No model in this repository uses a multi-instance activity; Flowable Design writes `flowable:collection`, which is kept. Iteration 1 keeps the reference as written.
- [`zac-restrictions.ts` copies the rules of `BpmnModelValidator`, so the two can drift apart.] → Throwaway POC; iteration 1 gets the rules, and the delegate class names, from the backend.
- [If this branch is merged into `main`, CLAUDE.md asks for the bpmn-js ADR in the same pull request.] → Decide before merging: keep the branch unmerged, or merge it with the ADR; the feature flag (D7) keeps the page hidden where it is off.

## Migration Plan

None. The page is new and stands alone; removing it removes the POC.
