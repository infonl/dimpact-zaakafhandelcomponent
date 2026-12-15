/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  DestroyRef,
  ElementRef,
  OnInit,
  ViewEncapsulation,
  afterNextRender,
  inject,
  signal,
  viewChild,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { FormControl, FormGroup, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatDialog } from "@angular/material/dialog";
import { MatExpansionPanelActionRow } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import {
  MatSidenavContainer,
  MatSidenavModule,
} from "@angular/material/sidenav";
import type BpmnFactory from "bpmn-js/lib/features/modeling/BpmnFactory";
import type Modeling from "bpmn-js/lib/features/modeling/Modeling";
import type { Element as BpmnElement } from "bpmn-js/lib/model/Types";
import type Modeler from "bpmn-js/lib/Modeler";
import type Canvas from "diagram-js/lib/core/Canvas";
import type ElementRegistry from "diagram-js/lib/core/ElementRegistry";
import type Selection from "diagram-js/lib/features/selection/Selection";
import { Subscription, firstValueFrom, merge } from "rxjs";
import {
  ConfirmDialogComponent,
  ConfirmDialogData,
} from "../../shared/confirm-dialog/confirm-dialog.component";
import { ZacInput } from "../../shared/form/input/input";
import { ZacSelect } from "../../shared/form/select/select";
import { SideNavComponent } from "../../shared/side-nav/side-nav.component";
import { AdminComponent } from "../admin/admin.component";
import { readFileContent } from "../bpmn-process-definitions/file.helper";
import {
  flowableRestrictionsModule,
  unsupportedElementKind,
} from "./flowable-restrictions";
import flowable from "./flowable.json";

const MENU_TITLE = "BPMN modeler (POC)";
const NEW_FILE_NAME = "nieuw-proces.bpmn";
const MIN_PANEL_WIDTH = 280;
const MIN_CANVAS_WIDTH = 300;

type FieldKind = "string" | "expression";

type CommandStackTrigger = "execute" | "undo" | "redo" | "clear" | null;

interface DelegateField {
  name: string;
  kind: FieldKind;
  value: string;
}

interface SelectedTask {
  type: "serviceTask" | "userTask";
  name: string;
}

interface ServiceTaskForm extends Record<string, FormControl<string>> {
  delegateClass: FormControl<string>;
  delegateExpression: FormControl<string>;
}

interface UserTaskForm extends Record<string, FormControl<string>> {
  assignee: FormControl<string>;
  candidateGroups: FormControl<string>;
  formKey: FormControl<string>;
  dueDate: FormControl<string>;
}

type FieldForm = {
  name: FormControl<string>;
  kind: FormControl<FieldKind>;
  value: FormControl<string>;
};

const FIELD_KINDS: FieldKind[] = ["string", "expression"];

// bpmn-moddle keeps these Flowable Design edge attributes, but reports every one of them as unknown
const IGNORED_IMPORT_WARNING =
  /^unknown attribute <flowable:((source|target)Docker[XY]|rotation)>/;

interface ModdleObject {
  $type: string;
  get(name: string): unknown;
}

interface UnsupportedElement {
  id: string;
  description: string;
}

interface ExtensionElements extends ModdleObject {
  values?: ModdleObject[];
}

// lets the browser remember the last chosen folder for this editor
const SAVE_FILE_PICKER_ID = "zac-bpmn-modeler";

// showSaveFilePicker is Chromium only and not part of the TypeScript DOM library
interface SaveFilePickerWindow {
  showSaveFilePicker(options: {
    id?: string;
    suggestedName?: string;
    types?: { description: string; accept: Record<string, string[]> }[];
  }): Promise<FileSystemFileHandle>;
}

function hasSaveFilePicker(
  target: Window,
): target is Window & SaveFilePickerWindow {
  return "showSaveFilePicker" in target;
}

// bpmn-js types import warnings as strings, but reports them as objects with a message
function warningMessage(warning: unknown) {
  return typeof warning === "object" && warning !== null && "message" in warning
    ? String(warning.message)
    : String(warning);
}

// written back on blur, so that one edit is one undo step
function textControl() {
  return new FormControl("", { nonNullable: true, updateOn: "blur" });
}

// default values stay empty, because the clear button of zac-input resets to them
function createFieldForm(field: DelegateField) {
  const form = new FormGroup<FieldForm>({
    name: textControl(),
    kind: new FormControl<FieldKind>("string", {
      nonNullable: true,
      validators: Validators.required,
    }),
    value: textControl(),
  });
  form.setValue(field);
  return form;
}

function textOf(value: unknown) {
  return typeof value === "string" ? value : "";
}

function isFlowableField(value: ModdleObject) {
  return value.$type === "flowable:Field";
}

@Component({
  standalone: true,
  templateUrl: "./bpmn-modeler-poc.component.html",
  styleUrls: ["./bpmn-modeler-poc.component.less"],
  // bpmn-js renders its own DOM, which the emulated encapsulation of its styles would not match
  encapsulation: ViewEncapsulation.None,
  imports: [
    MatButtonModule,
    MatExpansionPanelActionRow,
    MatIconModule,
    MatSidenavModule,
    SideNavComponent,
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
  protected readonly hasChanges = signal(false);
  protected readonly panelWidth = signal(420);
  protected readonly errorMessage = signal<string | null>(null);
  protected readonly importWarnings = signal<string[]>([]);
  protected readonly unsupportedElements = signal<UnsupportedElement[]>([]);
  protected readonly selected = signal<SelectedTask | null>(null);
  protected readonly bothDelegatesSet = signal(false);

  protected readonly serviceTaskForm = new FormGroup<ServiceTaskForm>({
    delegateClass: textControl(),
    delegateExpression: textControl(),
  });
  protected readonly userTaskForm = new FormGroup<UserTaskForm>({
    assignee: textControl(),
    candidateGroups: textControl(),
    formKey: textControl(),
    dueDate: textControl(),
  });
  protected readonly fieldForms = signal<FormGroup<FieldForm>[]>([]);
  protected readonly fieldKinds = FIELD_KINDS;
  protected readonly fieldKindLabel = (kind: FieldKind) =>
    kind === "string" ? "String" : "Expression";

  private modeler: Modeler | null = null;
  private destroyed = false;
  private changeCount = 0;
  private savedChangeCount: number | null = 0;
  private selectedElement: BpmnElement | null = null;
  private fieldFormsSubscription: Subscription | null = null;

  constructor() {
    super();
    afterNextRender(() => void this.createModeler());
    this.serviceTaskForm.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => {
        const { delegateClass, delegateExpression } =
          this.serviceTaskForm.getRawValue();
        this.updateProperties({
          "flowable:class": delegateClass || undefined,
          "flowable:delegateExpression": delegateExpression || undefined,
        });
      });
    this.userTaskForm.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => {
      const { assignee, candidateGroups, formKey, dueDate } =
        this.userTaskForm.getRawValue();
      this.updateProperties({
        "flowable:assignee": assignee || undefined,
        "flowable:candidateGroups": candidateGroups || undefined,
        "flowable:formKey": formKey || undefined,
        "flowable:dueDate": dueDate || undefined,
      });
    });
    this.destroyRef.onDestroy(() => {
      this.destroyed = true;
      this.fieldFormsSubscription?.unsubscribe();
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
    this.refreshSelected();
    await this.modeler.createDiagram();
    // an import keeps the zoom and scroll of the previous diagram
    const canvas = this.modeler.get<Canvas>("canvas");
    canvas.viewbox({ x: 0, y: 0, ...canvas.getSize() });
    this.fileName.set(NEW_FILE_NAME);
    this.modelOpened.set(true);
    this.resetChanges();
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
    const { xml } = await this.modeler.saveXML({ format: true });
    if (!xml) return;
    const blob = new Blob([xml], { type: "application/xml" });
    if (!hasSaveFilePicker(window)) {
      this.utilService.downloadBlobResponse(blob, this.fileName());
      this.markSaved();
      return;
    }
    try {
      const fileHandle = await window.showSaveFilePicker({
        id: SAVE_FILE_PICKER_ID,
        suggestedName: this.fileName(),
        types: [
          {
            description: "BPMN-bestand",
            accept: { "application/xml": [".bpmn"] },
          },
        ],
      });
      const writable = await fileHandle.createWritable();
      await writable.write(blob);
      await writable.close();
      this.fileName.set(fileHandle.name);
      this.markSaved();
    } catch (error) {
      if (error instanceof DOMException && error.name === "AbortError") return;
      this.errorMessage.set(
        `Het bestand kan niet worden opgeslagen: ${error instanceof Error ? error.message : String(error)}`,
      );
    }
  }

  protected addField() {
    this.writeFields([
      ...this.currentFields(),
      { name: "", kind: "string", value: "" },
    ]);
  }

  protected removeField(index: number) {
    this.writeFields(
      this.currentFields().filter((_field, fieldIndex) => fieldIndex !== index),
    );
  }

  private async createModeler() {
    const { default: BpmnModeler } = await import("bpmn-js/lib/Modeler");
    if (this.destroyed) return;
    this.modeler = new BpmnModeler({
      container: this.canvasElement().nativeElement,
      moddleExtensions: { flowable },
      additionalModules: [flowableRestrictionsModule],
    });
    this.modeler.on<{ newSelection: BpmnElement[] }>(
      "selection.changed",
      ({ newSelection }) => {
        this.selectedElement =
          newSelection.length === 1 ? newSelection[0] : null;
        this.refreshSelected();
      },
    );
    this.modeler.on<{ trigger: CommandStackTrigger }>(
      "commandStack.changed",
      ({ trigger }) => {
        this.trackChange(trigger);
        this.refreshSelected();
        this.refreshUnsupportedElements();
      },
    );
    this.modeler.on("import.done", () => this.refreshUnsupportedElements());
    await this.modeler.createDiagram();
    this.resetChanges();
    this.loading.set(false);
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

  private trackChange(trigger: CommandStackTrigger) {
    switch (trigger) {
      case "clear":
        this.resetChanges();
        return;
      case "execute":
        // a new change after undo drops the saved state from the redo stack
        if (
          this.savedChangeCount !== null &&
          this.changeCount < this.savedChangeCount
        ) {
          this.savedChangeCount = null;
        }
        this.changeCount++;
        break;
      case "redo":
        this.changeCount++;
        break;
      case "undo":
        this.changeCount--;
        break;
    }
    this.hasChanges.set(this.changeCount !== this.savedChangeCount);
  }

  // bpmn-js clears the command stack on import without a changed event
  private resetChanges() {
    this.changeCount = 0;
    this.markSaved();
  }

  private markSaved() {
    this.savedChangeCount = this.changeCount;
    this.hasChanges.set(false);
  }

  private async importXml(xml: string, fileName: string) {
    if (!this.modeler) return;
    this.errorMessage.set(null);
    this.selectedElement = null;
    this.refreshSelected();
    try {
      const { warnings } = await this.modeler.importXML(xml);
      this.importWarnings.set(
        warnings
          .map(warningMessage)
          .filter((message) => !IGNORED_IMPORT_WARNING.test(message)),
      );
      this.fileName.set(fileName);
      this.modelOpened.set(true);
      this.resetChanges();
      this.modeler.get<Canvas>("canvas").zoom("fit-viewport");
    } catch (error) {
      this.errorMessage.set(
        `Het bestand kan niet worden geopend: ${error instanceof Error ? error.message : String(error)}`,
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

  private refreshUnsupportedElements() {
    if (!this.modeler) return;
    this.unsupportedElements.set(
      this.modeler
        .get<ElementRegistry>("elementRegistry")
        .filter((element) => !("labelTarget" in element && element.labelTarget))
        .flatMap((element) => {
          const businessObject: ModdleObject = element.businessObject;
          const kind = unsupportedElementKind(businessObject);
          if (!kind) return [];
          const name = textOf(businessObject.get("name")) || element.id;
          return [{ id: element.id, description: `${kind} "${name}"` }];
        }),
    );
  }

  private refreshSelected() {
    const element = this.selectedElement;
    if (!element) {
      this.selected.set(null);
      return;
    }
    const businessObject: ModdleObject = element.businessObject;
    const name = textOf(businessObject.get("name")) || textOf(element.id);
    switch (businessObject.$type) {
      case "bpmn:ServiceTask": {
        const delegateClass = textOf(businessObject.get("flowable:class"));
        const delegateExpression = textOf(
          businessObject.get("flowable:delegateExpression"),
        );
        this.serviceTaskForm.setValue(
          { delegateClass, delegateExpression },
          { emitEvent: false },
        );
        this.bothDelegatesSet.set(!!delegateClass && !!delegateExpression);
        this.syncFieldForms(
          this.extensionValues(businessObject)
            .filter(isFlowableField)
            .map((field): DelegateField => {
              const expression = field.get("expression");
              return {
                name: textOf(field.get("name")),
                kind: expression === undefined ? "string" : "expression",
                value: textOf(expression ?? field.get("string")),
              };
            }),
        );
        this.selected.set({ type: "serviceTask", name });
        break;
      }
      case "bpmn:UserTask":
        this.userTaskForm.setValue(
          {
            assignee: textOf(businessObject.get("flowable:assignee")),
            candidateGroups: textOf(
              businessObject.get("flowable:candidateGroups"),
            ),
            formKey: textOf(businessObject.get("flowable:formKey")),
            dueDate: textOf(businessObject.get("flowable:dueDate")),
          },
          { emitEvent: false },
        );
        this.selected.set({ type: "userTask", name });
        break;
      default:
        this.selected.set(null);
    }
  }

  // keeps the form groups, and so the focus, when only the values change
  private syncFieldForms(fields: DelegateField[]) {
    const forms = this.fieldForms();
    if (forms.length === fields.length) {
      forms.forEach((form, index) =>
        form.setValue(fields[index], { emitEvent: false }),
      );
      return;
    }
    this.fieldFormsSubscription?.unsubscribe();
    const newForms = fields.map(createFieldForm);
    this.fieldFormsSubscription = merge(
      ...newForms.map((form) => form.valueChanges),
    ).subscribe(() => this.writeFields(this.currentFields()));
    this.fieldForms.set(newForms);
  }

  private currentFields(): DelegateField[] {
    return this.fieldForms().map((form) => form.getRawValue());
  }

  private extensionValues(businessObject: ModdleObject): ModdleObject[] {
    const extensionElements = businessObject.get("extensionElements") as
      | ExtensionElements
      | undefined;
    return extensionElements?.values ?? [];
  }

  private updateProperties(properties: Record<string, unknown>) {
    if (!this.modeler || !this.selectedElement) return;
    this.modeler
      .get<Modeling>("modeling")
      .updateProperties(this.selectedElement, properties);
  }

  private writeFields(fields: DelegateField[]) {
    const element = this.selectedElement;
    if (!this.modeler || !element) return;
    const bpmnFactory = this.modeler.get<BpmnFactory>("bpmnFactory");
    const modeling = this.modeler.get<Modeling>("modeling");
    const fieldElements = fields.map(({ name, kind, value }) =>
      bpmnFactory.create("flowable:Field", { name, [kind]: value }),
    );

    const businessObject: ModdleObject = element.businessObject;
    const extensionElements = businessObject.get("extensionElements") as
      | ExtensionElements
      | undefined;
    if (!extensionElements) {
      modeling.updateProperties(element, {
        extensionElements: bpmnFactory.create("bpmn:ExtensionElements", {
          values: fieldElements,
        }),
      });
      return;
    }

    // keep the fields where they were, between the other extension elements
    const values = extensionElements.values ?? [];
    const firstFieldIndex = values.findIndex(isFlowableField);
    const others = values.filter((value) => !isFlowableField(value));
    const insertAt = firstFieldIndex === -1 ? 0 : firstFieldIndex;
    modeling.updateModdleProperties(element, extensionElements, {
      values: [
        ...others.slice(0, insertAt),
        ...fieldElements,
        ...others.slice(insertAt),
      ],
    });
  }
}
