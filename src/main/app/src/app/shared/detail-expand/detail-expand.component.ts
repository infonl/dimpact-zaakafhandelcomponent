/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";

@Component({
  selector: "zac-detail-expand",
  template: `<div class="collapsible"><ng-content /></div>`,
  styleUrl: "./detail-expand.component.less",
  host: {
    "[attr.inert]": "expanded() ? null : ''",
    "[class.expanded]": "expanded()",
  },
})
export class DetailExpandComponent {
  readonly expanded = input.required<boolean>();
}
