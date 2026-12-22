/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { animate, style, transition, trigger } from "@angular/animations";
import { DatePipe } from "@angular/common";
import { HttpErrorResponse } from "@angular/common/http";
import {
  Component,
  ElementRef,
  computed,
  inject,
  input,
  signal,
  viewChild,
} from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatCardModule } from "@angular/material/card";
import { MatDialog } from "@angular/material/dialog";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { MatProgressSpinnerModule } from "@angular/material/progress-spinner";
import { MatTableModule } from "@angular/material/table";
import { MatTooltipModule } from "@angular/material/tooltip";
import { TranslatePipe } from "@ngx-translate/core";
import { injectMutation } from "@tanstack/angular-query-experimental";
import { FoutAfhandelingService } from "../../../fout-afhandeling/fout-afhandeling.service";
import {
  ConfirmDialogComponent,
  ConfirmDialogData,
} from "../../../shared/confirm-dialog/confirm-dialog.component";
import { FileDragAndDropDirective } from "../../../shared/directives/file-drag-and-drop.directive";
import { TypedMatCellDefDirective } from "../../../shared/directives/typed-mat-cell-def.directive";
import { EmptyPipe } from "../../../shared/pipes/empty.pipe";
import { StaticTextComponent } from "../../../shared/static-text/static-text.component";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { BpmnService } from "../../bpmn.service";
import { readFileContent } from "../file.helper";

@Component({
  selector: "zac-bpmn-process-definition-item",
  imports: [
    MatButtonModule,
    MatCardModule,
    MatIconModule,
    MatProgressSpinnerModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatTooltipModule,
    DatePipe,
    EmptyPipe,
    StaticTextComponent,
    TranslatePipe,
    FileDragAndDropDirective,
    MatExpansionModule,
  ],
  standalone: true,
  templateUrl: "./bpmn-process-definition-item.component.html",
  styleUrl: "./bpmn-process-definition-item.component.less",
  animations: [
    trigger("fadeSlide", [
      transition(":enter", [
        style({ opacity: 0 }),
        animate("750ms ease-in", style({ opacity: 1 })),
      ]),
      transition(":leave", [animate("750ms ease-out", style({ opacity: 0 }))]),
    ]),
  ],
})
export class BpmnProcessDefinitionItemComponent {
  private readonly dialog = inject(MatDialog);
  private readonly bpmnService = inject(BpmnService);
  private readonly foutAfhandelingService = inject(FoutAfhandelingService);

  readonly processDefinition =
    input.required<GeneratedType<"RestBpmnProcessDefinition">>();

  protected readonly bpmnFormFileInput =
    viewChild.required<ElementRef>("bpmnFormFileInput");

  protected readonly columns = [
    "index",
    "uploaded",
    "formKey",
    "title",
    "actions",
  ];

  protected readonly missingForms = computed(() =>
    (this.processDefinition().details?.forms ?? []).filter(
      (form) => !form.isUploaded,
    ),
  );

  private readonly forceHideWarning = signal(false);
  protected readonly showMissingWarning = computed(
    () => !this.forceHideWarning() && this.missingForms().length !== 0,
  );

  private readonly uploadProcessDefinitionFormsMutation = injectMutation(
    () => ({
      ...this.bpmnService.uploadProcessDefinitionForms(
        this.processDefinition().key,
      ),
      onSuccess: (_response, forms) => {
        if (forms.length >= this.missingForms().length) {
          this.forceHideWarning.set(true);
        }
      },
    }),
  );
  private readonly deleteProcessDefinitionFormsMutation = injectMutation(() =>
    this.bpmnService.deleteProcessDefinitionForms(),
  );

  protected readonly downloadMutation = injectMutation(() =>
    this.bpmnService.downloadProcessDefinitionZip(),
  );

  protected download() {
    const { key, version } = this.processDefinition();
    this.downloadMutation.mutate({ key, version });
  }

  protected uploadBpmnForm() {
    this.bpmnFormFileInput().nativeElement.click();
  }

  protected bpmnFormFileSelected(event: Event) {
    const target = event.target as HTMLInputElement | null;
    const files = Array.from(target?.files ?? []);
    if (target) target.value = "";
    this.uploadFiles(files);
  }

  protected bpmnFormFilesDropped(files: FileList) {
    this.uploadFiles(
      Array.from(files).filter((file) =>
        file.name.toLowerCase().endsWith(".json"),
      ),
    );
  }

  private uploadFiles(files: File[]) {
    if (!files.length) return;

    Promise.all(
      files.map((file) =>
        readFileContent(file).then((content) => ({
          filename: file.name,
          content,
        })),
      ),
    ).then(
      (forms) => this.uploadProcessDefinitionFormsMutation.mutate(forms),
      (error: unknown) =>
        this.foutAfhandelingService.foutAfhandelen(error as HttpErrorResponse),
    );
  }

  protected deleteBpmnForm(bpmnFormName: string) {
    this.dialog
      .open(ConfirmDialogComponent, {
        data: new ConfirmDialogData({
          key: "msg.bpmn.task-forms.delete.confirm",
          args: { naam: bpmnFormName },
        }),
      })
      .afterClosed()
      .subscribe((result) => {
        if (!result) return;
        this.deleteProcessDefinitionFormsMutation.mutate({
          processDefinitionKey: this.processDefinition().key,
          names: [bpmnFormName],
        });
      });
  }

  protected deleteAllOrphanedForms() {
    const orphanedForms = this.processDefinition().details?.orphanedForms ?? [];
    if (!orphanedForms.length) return;

    this.deleteProcessDefinitionFormsMutation.mutate({
      processDefinitionKey: this.processDefinition().key,
      names: orphanedForms.map(({ formKey }) => formKey),
    });
  }
}
