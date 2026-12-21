/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  DOCUMENT,
  ElementRef,
  inject,
  input,
  signal,
  viewChild,
} from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatDividerModule } from "@angular/material/divider";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer } from "@angular/material/sidenav";
import { MatToolbarModule } from "@angular/material/toolbar";
import { MatTooltipModule } from "@angular/material/tooltip";
import { TranslatePipe } from "@ngx-translate/core";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";

const ZOOM_STEP = 0.25;
const ZOOM_MIN = 0.25;
const ZOOM_MAX = 4;
const SCROLL_STEP = 100;

@Component({
  selector: "zac-zaak-process-flow",
  templateUrl: "./zaak-process-flow.component.html",
  standalone: true,
  styleUrl: "./zaak-process-flow.component.less",
  imports: [
    MatButtonModule,
    MatDividerModule,
    MatIconModule,
    MatToolbarModule,
    MatTooltipModule,
    StaticTextComponent,
    TranslatePipe,
  ],
  host: {
    "(document:keydown.ArrowUp)": "onArrowUp($event)",
    "(document:keydown.ArrowDown)": "onArrowDown($event)",
    "(document:keydown.ArrowLeft)": "onArrowLeft($event)",
    "(document:keydown.ArrowRight)": "onArrowRight($event)",
  },
})
export class ZaakProcessFlowComponent {
  private readonly document = inject(DOCUMENT);

  readonly sideNav = input.required<MatDrawer>();
  readonly zaak = input.required<GeneratedType<"RestZaak">>();
  protected readonly cacheBuster = Date.now();

  private readonly containerRef =
    viewChild<ElementRef<HTMLDivElement>>("diagramContainer");

  protected readonly zoomLevel = signal(1);

  protected onArrowUp(event: Event) {
    if (this.isInteractiveElementFocused()) return;
    event.preventDefault();
    this.zoomIn();
  }

  protected onArrowDown(event: Event) {
    if (this.isInteractiveElementFocused()) return;
    event.preventDefault();
    this.zoomOut();
  }

  protected onArrowLeft(event: Event) {
    if (this.isInteractiveElementFocused()) return;
    event.preventDefault();
    this.containerRef()?.nativeElement.scrollBy({
      left: -SCROLL_STEP,
      behavior: "smooth",
    });
  }

  protected onArrowRight(event: Event) {
    if (this.isInteractiveElementFocused()) return;
    event.preventDefault();
    this.containerRef()?.nativeElement.scrollBy({
      left: SCROLL_STEP,
      behavior: "smooth",
    });
  }

  private isInteractiveElementFocused(): boolean {
    const element = this.document.activeElement;
    if (!element) return false;
    const tag = element.tagName.toLowerCase();
    return (
      tag === "input" ||
      tag === "textarea" ||
      tag === "select" ||
      (element as HTMLElement).isContentEditable
    );
  }

  protected zoomIn() {
    this.zoomLevel.update((z) => Math.min(ZOOM_MAX, z + ZOOM_STEP));
  }

  protected zoomOut() {
    this.zoomLevel.update((z) => Math.max(ZOOM_MIN, z - ZOOM_STEP));
  }

  protected resetZoom() {
    this.zoomLevel.set(1);
  }
}
