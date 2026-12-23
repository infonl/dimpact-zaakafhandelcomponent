/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Directive, ElementRef, inject, input } from "@angular/core";

@Directive({ selector: "[zacBpmnNodeRow]", standalone: true })
export class BpmnNodeRowDirective {
  readonly el = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly key = input.required<string>({ alias: "zacBpmnNodeRow" });
}
