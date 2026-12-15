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
import { MatButtonModule } from "@angular/material/button";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import { MatInputModule } from "@angular/material/input";
import { MatSelectModule } from "@angular/material/select";
import {
  MatSidenavContainer,
  MatSidenavModule,
} from "@angular/material/sidenav";
import type BpmnFactory from "bpmn-js/lib/features/modeling/BpmnFactory";
import type Modeling from "bpmn-js/lib/features/modeling/Modeling";
import type Modeler from "bpmn-js/lib/Modeler";
import type { Element as BpmnElement } from "bpmn-js/lib/model/Types";
import type Canvas from "diagram-js/lib/core/Canvas";
import { SideNavComponent } from "../../shared/side-nav/side-nav.component";
import { AdminComponent } from "../admin/admin.component";
import { readFileContent } from "../bpmn-process-definitions/file.helper";
import flowable from "./flowable.json";

const MENU_TITLE = "BPMN editor";
const NEW_FILE_NAME = "nieuw-proces.bpmn";

type FieldKind = "string" | "expression";

interface DelegateField {
  name: string;
  kind: FieldKind;
  value: string;
}

type SelectedTask =
  | {
      type: "serviceTask";
      name: string;
      delegateClass: string;
      fields: DelegateField[];
    }
  | {
      type: "userTask";
      name: string;
      assignee: string;
      candidateGroups: string;
      formKey: string;
    };

type UserTaskAttribute = "assignee" | "candidateGroups" | "formKey";

interface ModdleObject {
  $type: string;
  get(name: string): unknown;
}

interface ExtensionElements extends ModdleObject {
  values?: ModdleObject[];
}

// lets the browser remember the last chosen folder for this editor
const SAVE_FILE_PICKER_ID = "zac-bpmn-editor";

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

function textOf(value: unknown) {
  return typeof value === "string" ? value : "";
}

function isFlowableField(value: ModdleObject) {
  return value.$type === "flowable:Field";
}

@Component({
  standalone: true,
  templateUrl: "./bpmn-editor.component.html",
  styleUrls: ["./bpmn-editor.component.less"],
  // bpmn-js renders its own DOM, which the emulated encapsulation of its styles would not match
  encapsulation: ViewEncapsulation.None,
  imports: [
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatSelectModule,
    MatSidenavModule,
    SideNavComponent,
  ],
})
export class BpmnEditorComponent extends AdminComponent implements OnInit {
  protected readonly sideNavContainer =
    viewChild.required<MatSidenavContainer>("sideNavContainer");
  private readonly canvasElement =
    viewChild.required<ElementRef<HTMLElement>>("canvas");
  private readonly fileInput =
    viewChild.required<ElementRef<HTMLInputElement>>("fileInput");

  private readonly destroyRef = inject(DestroyRef);

  protected readonly fileName = signal(NEW_FILE_NAME);
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal<string | null>(null);
  protected readonly importWarnings = signal<string[]>([]);
  protected readonly selected = signal<SelectedTask | null>(null);

  private modeler: Modeler | null = null;
  private destroyed = false;
  private selectedElement: BpmnElement | null = null;

  constructor() {
    super();
    afterNextRender(() => void this.createModeler());
    this.destroyRef.onDestroy(() => {
      this.destroyed = true;
      this.modeler?.destroy();
      this.modeler = null;
    });
  }

  ngOnInit() {
    this.setupMenu(MENU_TITLE);
  }

  protected selectFile() {
    this.fileInput().nativeElement.click();
  }

  protected async fileSelected(event: Event) {
    if (!(event.target instanceof HTMLInputElement)) return;
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    await this.importXml(await readFileContent(file), file.name);
  }

  protected async download() {
    if (!this.modeler) return;
    const { xml } = await this.modeler.saveXML({ format: true });
    if (!xml) return;
    const blob = new Blob([xml], { type: "application/xml" });
    if (!hasSaveFilePicker(window)) {
      this.utilService.downloadBlobResponse(blob, this.fileName());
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
    } catch (error) {
      if (error instanceof DOMException && error.name === "AbortError") return;
      this.errorMessage.set(
        `Het bestand kan niet worden opgeslagen: ${error instanceof Error ? error.message : String(error)}`,
      );
    }
  }

  protected setDelegateClass(value: string) {
    this.updateProperties({ "flowable:class": value || undefined });
  }

  protected setUserTaskAttribute(attribute: UserTaskAttribute, value: string) {
    this.updateProperties({ [`flowable:${attribute}`]: value || undefined });
  }

  protected setField(index: number, change: Partial<DelegateField>) {
    const task = this.selected();
    if (task?.type !== "serviceTask") return;
    this.writeFields(
      task.fields.map((field, fieldIndex) =>
        fieldIndex === index ? { ...field, ...change } : field,
      ),
    );
  }

  protected addField() {
    const task = this.selected();
    if (task?.type !== "serviceTask") return;
    this.writeFields([...task.fields, { name: "", kind: "string", value: "" }]);
  }

  protected removeField(index: number) {
    const task = this.selected();
    if (task?.type !== "serviceTask") return;
    this.writeFields(
      task.fields.filter((_field, fieldIndex) => fieldIndex !== index),
    );
  }

  private async createModeler() {
    const { default: BpmnModeler } = await import("bpmn-js/lib/Modeler");
    if (this.destroyed) return;
    this.modeler = new BpmnModeler({
      container: this.canvasElement().nativeElement,
      moddleExtensions: { flowable },
    });
    this.modeler.on<{ newSelection: BpmnElement[] }>(
      "selection.changed",
      ({ newSelection }) => {
        this.selectedElement =
          newSelection.length === 1 ? newSelection[0] : null;
        this.refreshSelected();
      },
    );
    this.modeler.on("commandStack.changed", () => this.refreshSelected());
    await this.modeler.createDiagram();
    this.loading.set(false);
  }

  private async importXml(xml: string, fileName: string) {
    if (!this.modeler) return;
    this.errorMessage.set(null);
    this.selectedElement = null;
    this.refreshSelected();
    try {
      const { warnings } = await this.modeler.importXML(xml);
      this.importWarnings.set(warnings.map(String));
      this.fileName.set(fileName);
      this.modeler.get<Canvas>("canvas").zoom("fit-viewport");
    } catch (error) {
      this.errorMessage.set(
        `Het bestand kan niet worden geopend: ${error instanceof Error ? error.message : String(error)}`,
      );
    }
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
      case "bpmn:ServiceTask":
        this.selected.set({
          type: "serviceTask",
          name,
          delegateClass: textOf(businessObject.get("flowable:class")),
          fields: this.extensionValues(businessObject)
            .filter(isFlowableField)
            .map((field) => {
              const expression = field.get("expression");
              return {
                name: textOf(field.get("name")),
                kind: expression === undefined ? "string" : "expression",
                value: textOf(expression ?? field.get("string")),
              };
            }),
        });
        break;
      case "bpmn:UserTask":
        this.selected.set({
          type: "userTask",
          name,
          assignee: textOf(businessObject.get("flowable:assignee")),
          candidateGroups: textOf(
            businessObject.get("flowable:candidateGroups"),
          ),
          formKey: textOf(businessObject.get("flowable:formKey")),
        });
        break;
      default:
        this.selected.set(null);
    }
  }

  private extensionValues(businessObject: ModdleObject): ModdleObject[] {
    const extensionElements = businessObject.get("extensionElements") as
      ExtensionElements | undefined;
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
      ExtensionElements | undefined;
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
