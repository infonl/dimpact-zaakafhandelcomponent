/*
 * SPDX-FileCopyrightText: 2023 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Directive, output } from "@angular/core";

@Directive({
  selector: "[zacDropZone]",
  host: {
    "[style.border]": "border",
    "(dragover)": "onDragOver($event)",
    "(dragleave)": "onDragLeave($event)",
    "(drop)": "ondrop($event)",
  },
})
export class FileDragAndDropDirective {
  readonly fileDropped = output<FileList>();
  protected border = "solid transparent";

  public onDragOver(evt: DragEvent) {
    evt.preventDefault();
    evt.stopPropagation();
    this.border = "dotted #FF4D2A";
  }

  public onDragLeave(evt: DragEvent) {
    evt.preventDefault();
    evt.stopPropagation();
    this.border = "solid transparent";
  }

  public ondrop(evt: DragEvent) {
    evt.preventDefault();
    evt.stopPropagation();
    this.border = "solid transparent";
    const files = evt.dataTransfer?.files;
    if (!files?.length) return;

    this.fileDropped.emit(files);
  }
}
