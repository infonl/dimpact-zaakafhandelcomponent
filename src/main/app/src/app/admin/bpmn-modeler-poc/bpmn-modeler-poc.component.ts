/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  DestroyRef,
  ElementRef,
  HostListener,
  OnInit,
  ViewEncapsulation,
  afterNextRender,
  computed,
  inject,
  linkedSignal,
  signal,
  viewChild,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { FormArray, FormControl, FormGroup } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatCardModule } from "@angular/material/card";
import { MatDialog } from "@angular/material/dialog";
import { MatIconModule } from "@angular/material/icon";
import {
  MatSidenavContainer,
  MatSidenavModule,
} from "@angular/material/sidenav";
import { MatTableModule } from "@angular/material/table";
import type BpmnFactory from "bpmn-js/lib/features/modeling/BpmnFactory";
import type Modeling from "bpmn-js/lib/features/modeling/Modeling";
import type { Element as BpmnElement } from "bpmn-js/lib/model/Types";
import type Modeler from "bpmn-js/lib/Modeler";
import type Canvas from "diagram-js/lib/core/Canvas";
import type ElementRegistry from "diagram-js/lib/core/ElementRegistry";
import type Selection from "diagram-js/lib/features/selection/Selection";
import { firstValueFrom } from "rxjs";
import {
  ConfirmDialogComponent,
  ConfirmDialogData,
} from "../../shared/confirm-dialog/confirm-dialog.component";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { ZacCheckbox } from "../../shared/form/checkbox/checkbox";
import { ZacInput } from "../../shared/form/input/input";
import { ZacSelect } from "../../shared/form/select/select";
import { SideNavComponent } from "../../shared/side-nav/side-nav.component";
import { AdminComponent } from "../admin/admin.component";
import { readFileContent } from "../bpmn-process-definitions/file.helper";
import flowable from "./flowable.json";
import {
  ModdleObject,
  delegateFieldsOf,
  extensionElementsOf,
  relevantImportWarnings,
  replaceFields,
  textOf,
} from "./moddle";
import { newDiagramXml } from "./new-diagram";
import {
  AttributeForm,
  DelegateField,
  FIELD_KINDS,
  FIELD_KIND_LABELS,
  FieldForm,
  FieldKind,
  SERVICE_TASK_ATTRIBUTES,
  USER_TASK_ATTRIBUTES,
  attributeProperties,
  attributeValues,
  createFieldForm,
  sameFields,
  textControl,
} from "./panel-form";
import { hasSaveFilePicker, saveWithFilePicker } from "./save-file-picker";
import {
  conditionOf,
  hasSequenceFlowPanel,
  isDefaultFlow,
  routeOf,
} from "./sequence-flow";
import {
  UnsupportedElement,
  groupByViolation,
  problemsOf,
  zacRestrictionsModule,
} from "./zac-restrictions";

const MENU_TITLE = "BPMN-modeler (POC)";
const NEW_FILE_NAME = "nieuw-proces.bpmn";
const MIN_PANEL_WIDTH = 280;
const MIN_CANVAS_WIDTH = 300;
const MAX_UNSUPPORTED_ELEMENTS_OPENED = 3;
const UNSUPPORTED_MARKER = "zac-unsupported";
const HIGHLIGHTED_MARKER = "zac-highlighted";

function errorText(error: unknown) {
  return error instanceof Error ? error.message : String(error);
}

function importWarningsOf(error: unknown): unknown[] {
  return error instanceof Error &&
    "warnings" in error &&
    Array.isArray(error.warnings)
    ? error.warnings
    : [];
}

type CommandStackTrigger = "execute" | "undo" | "redo" | "clear" | null;

type PanelElementType = "serviceTask" | "userTask" | "sequenceFlow";

const PANEL_TITLES: Record<PanelElementType, string> = {
  serviceTask: "Service task",
  userTask: "User task",
  sequenceFlow: "Sequence flow",
};

interface UnsupportedRow extends UnsupportedElement {
  editable: boolean;
}

// the elements that the properties card can edit
function hasPropertiesCard(businessObject: ModdleObject) {
  switch (businessObject.$type) {
    case "bpmn:ServiceTask":
    case "bpmn:UserTask":
      return true;
    case "bpmn:SequenceFlow":
      return hasSequenceFlowPanel(businessObject);
    default:
      return false;
  }
}

interface PanelElement {
  type: PanelElementType;
  name: string;
  detail?: string;
}

@Component({
  standalone: true,
  templateUrl: "./bpmn-modeler-poc.component.html",
  styleUrls: ["./bpmn-modeler-poc.component.less"],
  // bpmn-js renders its own DOM, which the emulated encapsulation of its styles would not match
  encapsulation: ViewEncapsulation.None,
  imports: [
    MatButtonModule,
    MatCardModule,
    MatIconModule,
    MatSidenavModule,
    MatTableModule,
    SideNavComponent,
    TypedMatCellDefDirective,
    ZacCheckbox,
    ZacInput,
    ZacSelect,
  ],
})
export class BpmnModelerPocComponent extends AdminComponent implements OnInit {
  protected readonly sideNavContainer =
    viewChild.required<MatSidenavContainer>("sideNavContainer");
  private readonly canvasElement =
    viewChild.required<ElementRef<HTMLElement>>("canvas");
  private readonly fileInput =
    viewChild.required<ElementRef<HTMLInputElement>>("fileInput");

  private readonly destroyRef = inject(DestroyRef);
  private readonly dialog = inject(MatDialog);

  protected readonly fileName = signal(NEW_FILE_NAME);
  protected readonly loading = signal(true);
  protected readonly modelOpened = signal(false);
  protected readonly panelWidth = signal(420);
  protected readonly errorMessage = signal<string | null>(null);
  protected readonly importWarnings = signal<string[]>([]);
  protected readonly unsupportedElements = signal<UnsupportedRow[]>([]);
  protected readonly unsupportedRows = computed(() =>
    groupByViolation(this.unsupportedElements()).flatMap(
      (group) => group.elements,
    ),
  );
  private readonly unsupportedCount = computed(
    () => this.unsupportedElements().length,
  );
  // opens again only when the number of parts changes, so an edit keeps the choice of the user
  protected readonly unsupportedElementsOpened = linkedSignal(
    () => this.unsupportedCount() <= MAX_UNSUPPORTED_ELEMENTS_OPENED,
  );
  protected readonly unsupportedColumns = ["icon", "text", "show"];
  protected readonly panelTitles = PANEL_TITLES;
  protected readonly panelElement = signal<PanelElement | null>(null);

  protected readonly serviceTaskForm = new FormGroup<
    AttributeForm<typeof SERVICE_TASK_ATTRIBUTES>
  >({
    delegateClass: textControl(),
  });
  protected readonly userTaskForm = new FormGroup<
    AttributeForm<typeof USER_TASK_ATTRIBUTES>
  >({
    assignee: textControl(),
    candidateGroups: textControl(),
    formKey: textControl(),
    dueDate: textControl(),
  });
  protected readonly sequenceFlowForm = new FormGroup({
    name: textControl(),
    condition: textControl(),
    isDefault: new FormControl(false, { nonNullable: true }),
  });
  protected readonly fieldForms = new FormArray<FormGroup<FieldForm>>([]);
  protected readonly fieldKinds = FIELD_KINDS;
  protected readonly fieldKindLabel = (kind: FieldKind) =>
    FIELD_KIND_LABELS[kind];

  private readonly changeCount = signal(0);
  private readonly savedChangeCount = signal<number | null>(0);
  protected readonly hasChanges = computed(
    () => this.changeCount() !== this.savedChangeCount(),
  );

  private modeler: Modeler | null = null;
  private selectedElement: BpmnElement | null = null;
  private highlightedId: string | null = null;

  constructor() {
    super();
    afterNextRender(() => void this.createModeler());
    this.serviceTaskForm.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() =>
        this.updateProperties(
          attributeProperties(
            SERVICE_TASK_ATTRIBUTES,
            this.serviceTaskForm.getRawValue(),
          ),
        ),
      );
    this.userTaskForm.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() =>
        this.updateProperties(
          attributeProperties(
            USER_TASK_ATTRIBUTES,
            this.userTaskForm.getRawValue(),
          ),
        ),
      );
    this.fieldForms.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.writeFields(this.fieldForms.getRawValue()));
    this.sequenceFlowForm.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.writeSequenceFlow());
    this.destroyRef.onDestroy(() => {
      this.modeler?.destroy();
      this.modeler = null;
    });
  }

  ngOnInit() {
    this.setupMenu(MENU_TITLE);
  }

  protected startPanelResize(event: PointerEvent) {
    if (!(event.target instanceof HTMLElement)) return;
    const handle = event.target;
    const startX = event.clientX;
    const startWidth = this.panelWidth();
    const maxWidth =
      startWidth +
      this.canvasElement().nativeElement.clientWidth -
      MIN_CANVAS_WIDTH;
    handle.setPointerCapture(event.pointerId);
    const resize = (moveEvent: PointerEvent) =>
      this.panelWidth.set(
        Math.min(
          maxWidth,
          Math.max(MIN_PANEL_WIDTH, startWidth + startX - moveEvent.clientX),
        ),
      );
    handle.addEventListener("pointermove", resize);
    handle.addEventListener(
      "lostpointercapture",
      () => {
        handle.removeEventListener("pointermove", resize);
        this.modeler?.get<Canvas>("canvas").resized();
      },
      { once: true },
    );
  }

  async canLeave() {
    return !this.hasChanges() || (await this.confirmDiscardChanges()) === true;
  }

  @HostListener("window:beforeunload", ["$event"])
  protected warnBeforeUnload(event: BeforeUnloadEvent) {
    if (this.hasChanges()) event.preventDefault();
  }

  protected async selectFile() {
    if (this.hasChanges() && !(await this.confirmDiscardChanges())) return;
    this.fileInput().nativeElement.click();
  }

  protected async newModel() {
    if (!this.modeler) return;
    if (this.hasChanges() && !(await this.confirmDiscardChanges())) return;
    this.errorMessage.set(null);
    this.importWarnings.set([]);
    this.selectedElement = null;
    this.refreshPanel();
    await this.modeler.importXML(newDiagramXml());
    // an import keeps the zoom and scroll of the previous diagram
    const canvas = this.modeler.get<Canvas>("canvas");
    canvas.viewbox({ x: 0, y: 0, ...canvas.getSize() });
    this.markModelOpened(NEW_FILE_NAME);
  }

  protected async fileSelected(event: Event) {
    if (!(event.target instanceof HTMLInputElement)) return;
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    await this.importXml(await readFileContent(file), file.name);
  }

  protected async save() {
    if (!this.modeler) return;
    const errorCount = this.unsupportedElements().length;
    if (errorCount && !(await this.confirmExportWithErrors(errorCount))) return;
    this.errorMessage.set(null);
    // an edit made while the file is written is not in this file
    const changeCountOfFile = this.changeCount();
    const { xml } = await this.modeler.saveXML({ format: true });
    if (!xml) return;
    const blob = new Blob([xml], { type: "application/xml" });
    if (!hasSaveFilePicker()) {
      this.utilService.downloadBlobResponse(blob, this.fileName());
      this.markSaved(changeCountOfFile);
      return;
    }
    try {
      const savedFileName = await saveWithFilePicker(blob, this.fileName());
      if (savedFileName === null) return;
      this.fileName.set(savedFileName);
      this.markSaved(changeCountOfFile);
    } catch (error) {
      this.errorMessage.set(
        `Het bestand kan niet worden opgeslagen: ${errorText(error)}`,
      );
    }
  }

  protected addField() {
    this.writeFields([
      ...this.fieldForms.getRawValue(),
      { name: "", kind: "string", value: "" },
    ]);
  }

  protected removeField(index: number) {
    this.writeFields(
      this.fieldForms
        .getRawValue()
        .filter((_field, fieldIndex) => fieldIndex !== index),
    );
  }

  private async createModeler() {
    try {
      const { default: BpmnModeler } = await import("bpmn-js/lib/Modeler");
      if (this.destroyRef.destroyed) return;
      this.modeler = new BpmnModeler({
        container: this.canvasElement().nativeElement,
        moddleExtensions: { flowable },
        additionalModules: [zacRestrictionsModule],
      });
      this.modeler.on<{ newSelection: BpmnElement[] }>(
        "selection.changed",
        ({ newSelection }) => {
          this.selectedElement =
            newSelection.length === 1 ? newSelection[0] : null;
          this.refreshPanel();
        },
      );
      this.modeler.on<{ trigger: CommandStackTrigger }>(
        "commandStack.changed",
        ({ trigger }) => {
          // the first edit on the starting canvas makes it a new model
          this.modelOpened.set(true);
          this.trackChange(trigger);
          this.refreshPanel();
          this.refreshUnsupportedElements();
        },
      );
      this.modeler.on("import.done", () => this.refreshUnsupportedElements());
      await this.modeler.importXML(newDiagramXml());
      this.resetChanges();
      this.loading.set(false);
    } catch (error) {
      this.errorMessage.set(
        `De modeler kan niet worden geladen: ${errorText(error)}`,
      );
    }
  }

  private confirmDiscardChanges() {
    return firstValueFrom(
      this.dialog
        .open(ConfirmDialogComponent, {
          data: new ConfirmDialogData(
            `${this.fileName()} heeft wijzigingen die nog niet zijn opgeslagen. Wil je doorgaan zonder deze wijzigingen op te slaan?`,
            undefined,
            undefined,
            {
              bevestigLabel: "Doorgaan zonder opslaan",
              annuleerLabel: "Annuleren",
            },
          ),
        })
        .afterClosed(),
    );
  }

  private confirmExportWithErrors(errorCount: number) {
    const errors = errorCount === 1 ? "1 fout" : `${errorCount} fouten`;
    return firstValueFrom(
      this.dialog
        .open(ConfirmDialogComponent, {
          data: new ConfirmDialogData(
            `${this.fileName()} bevat ${errors}. ZAC weigert dit model mogelijk bij het uploaden, of het proces werkt niet goed. Weet je zeker dat je het wilt exporteren?`,
            undefined,
            undefined,
            {
              bevestigLabel: "Doorgaan met exporteren",
              annuleerLabel: "Annuleren",
            },
          ),
        })
        .afterClosed(),
    );
  }

  private trackChange(trigger: CommandStackTrigger) {
    switch (trigger) {
      case "execute": {
        const savedChangeCount = this.savedChangeCount();
        // a new change after undo drops the saved state from the redo stack
        if (
          savedChangeCount !== null &&
          this.changeCount() < savedChangeCount
        ) {
          this.savedChangeCount.set(null);
        }
        this.changeCount.update((count) => count + 1);
        break;
      }
      case "redo":
        this.changeCount.update((count) => count + 1);
        break;
      case "undo":
        this.changeCount.update((count) => count - 1);
        break;
    }
  }

  // bpmn-js clears the command stack on import without a changed event
  private resetChanges() {
    this.changeCount.set(0);
    this.markSaved(0);
  }

  private markSaved(changeCount: number) {
    this.savedChangeCount.set(changeCount);
  }

  private markModelOpened(fileName: string) {
    this.fileName.set(fileName);
    this.modelOpened.set(true);
    this.resetChanges();
  }

  private async importXml(xml: string, fileName: string) {
    if (!this.modeler) return;
    this.errorMessage.set(null);
    this.selectedElement = null;
    this.refreshPanel();
    const previousDefinitions = this.modeler.getDefinitions();
    try {
      const { warnings } = await this.modeler.importXML(xml);
      this.importWarnings.set(relevantImportWarnings(warnings));
      this.markModelOpened(fileName);
      this.modeler.get<Canvas>("canvas").zoom("fit-viewport");
    } catch (error) {
      // bpmn-js replaces the model before a failure after parsing, such as a file without a diagram
      if (this.modeler.getDefinitions() !== previousDefinitions) {
        this.importWarnings.set(
          relevantImportWarnings(importWarningsOf(error)),
        );
        this.markModelOpened(fileName);
      }
      this.errorMessage.set(
        `Het bestand kan niet worden geopend: ${errorText(error)}`,
      );
    }
  }

  protected showElement(id: string) {
    if (!this.modeler) return;
    const element = this.modeler
      .get<ElementRegistry>("elementRegistry")
      .get(id);
    if (!element) return;
    this.modeler.get<Selection>("selection").select(element);
    this.modeler.get<Canvas>("canvas").scrollToElement(element);
  }

  protected highlightElement(id: string | null) {
    if (!this.modeler) return;
    const canvas = this.modeler.get<Canvas>("canvas");
    const registry = this.modeler.get<ElementRegistry>("elementRegistry");
    if (this.highlightedId && registry.get(this.highlightedId)) {
      canvas.removeMarker(this.highlightedId, HIGHLIGHTED_MARKER);
    }
    const element = id ? registry.get(id) : undefined;
    this.highlightedId = element ? element.id : null;
    if (element) canvas.addMarker(element.id, HIGHLIGHTED_MARKER);
  }

  private refreshUnsupportedElements() {
    if (!this.modeler) return;
    const unsupportedElements = this.modeler
      .get<ElementRegistry>("elementRegistry")
      // skips labels and the drill-down plane of a collapsed subprocess, which share the element of their shape
      .filter((element) => element.id === element.businessObject.id)
      .flatMap((element) => {
        const businessObject: ModdleObject = element.businessObject;
        const name = textOf(businessObject.get("name")) || element.id;
        const editable = hasPropertiesCard(businessObject);
        return problemsOf(businessObject).map((violation) => ({
          id: element.id,
          name,
          violation,
          editable,
        }));
      });
    this.unsupportedElements.set(unsupportedElements);
    // a fixed part loses its row, so its mouseleave never comes
    if (
      this.highlightedId &&
      !unsupportedElements.some(({ id }) => id === this.highlightedId)
    ) {
      this.highlightElement(null);
    }
    this.markUnsupportedElements(
      new Set(unsupportedElements.map((element) => element.id)),
    );
  }

  private markUnsupportedElements(unsupportedIds: Set<string>) {
    if (!this.modeler) return;
    const canvas = this.modeler.get<Canvas>("canvas");
    for (const element of this.modeler
      .get<ElementRegistry>("elementRegistry")
      .getAll()) {
      if (unsupportedIds.has(element.id)) {
        canvas.addMarker(element.id, UNSUPPORTED_MARKER);
      } else {
        canvas.removeMarker(element.id, UNSUPPORTED_MARKER);
      }
    }
  }

  private refreshPanel() {
    const element = this.selectedElement;
    if (!element) {
      this.panelElement.set(null);
      return;
    }
    const businessObject: ModdleObject = element.businessObject;
    const name = textOf(businessObject.get("name")) || element.id;
    switch (businessObject.$type) {
      case "bpmn:ServiceTask": {
        this.serviceTaskForm.patchValue(
          attributeValues(SERVICE_TASK_ATTRIBUTES, businessObject),
          { emitEvent: false },
        );
        this.syncFieldForms(delegateFieldsOf(businessObject));
        this.panelElement.set({ type: "serviceTask", name });
        break;
      }
      case "bpmn:UserTask":
        this.userTaskForm.patchValue(
          attributeValues(USER_TASK_ATTRIBUTES, businessObject),
          { emitEvent: false },
        );
        this.panelElement.set({ type: "userTask", name });
        break;
      case "bpmn:SequenceFlow":
        if (!hasSequenceFlowPanel(businessObject)) {
          this.panelElement.set(null);
          break;
        }
        this.sequenceFlowForm.setValue(
          {
            name: textOf(businessObject.get("name")),
            condition: conditionOf(businessObject),
            isDefault: isDefaultFlow(businessObject),
          },
          { emitEvent: false },
        );
        // Flowable ignores the condition of the default flow
        if (isDefaultFlow(businessObject)) {
          this.sequenceFlowForm.controls.condition.disable({
            emitEvent: false,
          });
        } else {
          this.sequenceFlowForm.controls.condition.enable({ emitEvent: false });
        }
        this.panelElement.set(
          this.sequenceFlowPanel(element.id, businessObject),
        );
        break;
      default:
        this.panelElement.set(null);
    }
  }

  // keeps the form groups, and so the focus, when only the values change
  private syncFieldForms(fields: DelegateField[]) {
    if (this.fieldForms.length === fields.length) {
      this.fieldForms.setValue(fields, { emitEvent: false });
      return;
    }
    this.fieldForms.clear({ emitEvent: false });
    fields.forEach((field) =>
      this.fieldForms.push(createFieldForm(field), { emitEvent: false }),
    );
  }

  // a cleared zac-input emits again as null, and a blur after typing emits even an unchanged value
  private updateProperties(properties: Record<string, unknown>) {
    const element = this.selectedElement;
    if (!this.modeler || !element) return;
    const businessObject: ModdleObject = element.businessObject;
    const changesNothing = Object.entries(properties).every(
      ([property, value]) => businessObject.get(property) === value,
    );
    if (changesNothing) return;
    this.modeler
      .get<Modeling>("modeling")
      .updateProperties(element, properties);
  }

  // overlapping branches of a Flowable Design layout look the same on the canvas, so the header names the route
  private sequenceFlowPanel(
    id: string,
    sequenceFlow: ModdleObject,
  ): PanelElement {
    const route = routeOf(sequenceFlow);
    const flowName = textOf(sequenceFlow.get("name"));
    return flowName
      ? { type: "sequenceFlow", name: flowName, detail: `Id: ${id} · ${route}` }
      : { type: "sequenceFlow", name: route, detail: `Id: ${id}` };
  }

  // bpmn-js removes the condition of a new default flow, and the default of a flow that gets a condition, in the same undo step
  private writeSequenceFlow() {
    const flow = this.selectedElement;
    if (!this.modeler || !flow || !("source" in flow) || !flow.source) return;
    const businessObject: ModdleObject = flow.businessObject;
    const modeling = this.modeler.get<Modeling>("modeling");
    const { name, condition, isDefault } = this.sequenceFlowForm.getRawValue();

    if (textOf(name) !== textOf(businessObject.get("name"))) {
      modeling.updateProperties(flow, { name: name || undefined });
    }
    if (textOf(condition) !== conditionOf(businessObject)) {
      modeling.updateProperties(flow, {
        conditionExpression: condition
          ? this.modeler
              .get<BpmnFactory>("bpmnFactory")
              .create("bpmn:FormalExpression", { body: condition })
          : undefined,
      });
    }
    if (isDefault !== isDefaultFlow(businessObject)) {
      modeling.updateProperties(flow.source, {
        default: isDefault ? businessObject : undefined,
      });
    }
  }

  private writeFields(fields: DelegateField[]) {
    const element = this.selectedElement;
    if (!this.modeler || !element) return;
    if (sameFields(fields, delegateFieldsOf(element.businessObject))) return;
    const bpmnFactory = this.modeler.get<BpmnFactory>("bpmnFactory");
    const modeling = this.modeler.get<Modeling>("modeling");
    const fieldElements = fields.map(({ name, kind, value }) =>
      bpmnFactory.create("flowable:Field", { name, [kind]: value }),
    );

    const extensionElements = extensionElementsOf(element.businessObject);
    if (!extensionElements) {
      modeling.updateProperties(element, {
        extensionElements: bpmnFactory.create("bpmn:ExtensionElements", {
          values: fieldElements,
        }),
      });
      return;
    }

    modeling.updateModdleProperties(element, extensionElements, {
      values: replaceFields(extensionElements.values ?? [], fieldElements),
    });
  }
}
