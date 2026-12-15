## Context

See proposal.md for the motivation. The current state on `main`:

- **The upload screen.** `admin/bpmn-process-definitions/` uploads a `.bpmn` file to `bpmn-process-definitions`
  (`BpmnProcessDefinitionRestService`). The route `bpmn-procesdefinities` in `admin/admin.routes.ts` is lazy and has no
  route guard; no admin route has one. Access to the admin is limited by the toolbar link and by the backend rights.
- **The admin menu** is built in `AdminComponent.setupMenu` (`admin/admin/admin.component.ts`), which every admin page
  extends.
- **The models.** The models in `src/itest/resources/bpmn/**/*.bpmn` were exported by Flowable Design 2026.1.1. They
  use these `flowable:` items:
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

**Non-Goals:** tests other than the smoke spec, ZAC data in drop-downs, comboboxes, validation while modelling,
uploading from the editor, i18n, an ADR, any backend change.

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
`element-name`. It covers the attributes as extensions of the BPMN model types that carry them, `Field` (`name`, `string`,
`expression`), `String` and `Expression` (body), `ExecutionListener`, and the four Flowable Design elements as types
with a body. They must be declared: moddle drops an unknown element in a namespace it knows, so registering the
`flowable` package without them would lose data. The descriptor is passed as `moddleExtensions: { flowable }`.

The `flowable:sourceDockerX/Y` and `targetDockerX/Y` attributes of `bpmndi:BPMNEdge` and `flowable:rotation` of
`bpmndi:BPMNLabel` are not declared: a type that extends a `bpmndi:` type from a package with `tagAlias: lowerCase`
makes moddle write the edge as `<bpmndi:bPMNEdge>`, which Flowable does not read. Undeclared, moddle keeps them as
generic attributes, and the panel hides their import warnings. The extension types have names of
their own (`ServiceTaskAttributes` and so on), not the names of the BPMN types they extend.

moddle does not write `typeLanguage` and `expressionLanguage` on `definitions` when they have the BPMN default value,
as in all ZAC models. Flowable does not read them, so this loses nothing.

There is no `design:` descriptor: moddle keeps attributes and elements of an unknown namespace as generic elements and
writes them back unchanged. The smoke spec (D5) proves this for both namespaces.

### D3: A free text properties panel that writes through `modeling`

The panel listens to `selection.changed` and `element.changed`. For a `bpmn:ServiceTask` it shows `flowable:class`,
`flowable:delegateExpression` (with a message when both are filled in) and the `flowable:field` list (name, a string/expression choice and the value), with add and remove. For a `bpmn:UserTask`
it shows `flowable:assignee`, `flowable:candidateGroups`, `flowable:formKey` and
`flowable:dueDate`. The panel lists the import warnings, except the 'unknown attribute' warnings of the edge attributes
of D2, which bpmn-moddle reports for every edge. Every change goes through the
`modeling` service (`updateProperties`, or `updateModdleProperties` for the `extensionElements`), so undo and redo keep
working. The panel does not touch the Flowable Design element `static-form-key`: Flowable reads the `formKey`
attribute, and the stale element is accepted for the POC (see Risks).

The component is standalone, uses `inject()` as `private readonly` fields, signals and `viewChild`, no getters, no
`any` and no hard-coded colours (only existing theme tokens). All text is Dutch in the template.

### D4: The bpmn.io logo stays visible

The page is a flex row: the canvas on the left, the panel with the file name and the 'Bestand openen' and 'Bestand opslaan' buttons
in a column on the right. The title is in the bar above the page, as on the other pages. Nothing lies over the canvas, so the bpmn.io logo at the bottom right stays fully visible, as the bpmn.io
licence asks. 'Bestand opslaan' calls `saveXML({ format: true })` and opens the 'Save as' dialog of the browser (`showSaveFilePicker`) with
the name the file was opened with, so the user picks the folder. Browsers without that dialog download the file.

### D6: Hide or disable what Flowable 8 does not support, and the script task

The flowable-bpmn-converter and flowable-engine 8.0.0 jars show what Flowable cannot run: it has no parser for link
events, no parse handler for the complex gateway, and no converter for a group. `flowable-restrictions.ts` is a
diagram-js module, passed as `additionalModules`, that runs after the providers of bpmn-js:
- the replace menu shows 'Complex gateway', 'Link intermediate catch event' and 'Link intermediate throw event' as
  disabled with 'Niet ondersteund door Flowable'; the popup menu of diagram-js supports a disabled entry;
- the replace menu has no 'Script task': a script task runs code on the ZAC server;
- the palette has no 'Create group', because a palette entry has no disabled state.

The criterion is what Flowable supports, not what ZAC uses: elements that Flowable runs but ZAC has no delegate or form
for, such as a send task or a message event, stay available. A model that already contains one of these elements
still opens and saves unchanged. The panel then lists each of these elements under 'Dit model bevat onderdelen die ZAC
niet ondersteunt'; a click selects the element on the canvas. The list follows every change, so it empties once the
elements are removed. A check of delegate classes and expressions against ZAC needs a list from the backend and waits
for iteration 1.

### D5: One smoke spec as the only test

One Jest spec reads `src/itest/resources/bpmn/itProcessDefinition.bpmn`, imports it with `bpmn-moddle` and
`flowable.json`, exports it again and checks that every `flowable:class`, every `flowable:field` with its value, and
every `design:` attribute and element is still present. bpmn-moddle and its dependencies are ESM without a type
declaration for the main export, so `jest.config.js` lists `bpmn-moddle`, `moddle`, `moddle-xml`, `saxen` and
`min-dash` in `transformIgnorePatterns`, next to the ESM packages already there, and `bpmn-moddle.d.ts` declares the
part of the API that the spec uses.

## Risks / Trade-offs

- [The panel edits `flowable:formKey` but not the Flowable Design element `flowable:static-form-key`, so the two can
  differ after an edit.] → Flowable runs on the attribute. Iteration 1 decides whether to keep, update or drop the
  Flowable Design elements.
- [`saveXML({ format: true })` reformats the file and moves the namespace declarations.] → Allowed: the round trip is
  about data, not formatting.
- [The descriptor covers only what the itest models use. A production model with other Flowable items can lose data.]
  → Throwaway POC; iteration 1 needs a full Flowable descriptor, checked against the production models.

## Migration Plan

None. The page is new and stands alone; removing it removes the POC.
