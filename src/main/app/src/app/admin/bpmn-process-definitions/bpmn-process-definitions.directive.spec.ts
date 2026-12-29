/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { By } from "@angular/platform-browser";
import { render } from "@testing-library/angular";
import { BpmnNodeRowDirective } from "./bpmn-process-definitions.directive";

const renderDirective = async () => {
  const { fixture } = await render(`<div [zacBpmnNodeRow]="key"></div>`, {
    imports: [BpmnNodeRowDirective],
    componentProperties: { key: "test-key" },
  });
  const directive = fixture.debugElement
    .query(By.directive(BpmnNodeRowDirective))
    .injector.get(BpmnNodeRowDirective);
  return { directive };
};

describe(BpmnNodeRowDirective.name, () => {
  it("should expose the bound key via the key signal", async () => {
    const { directive } = await renderDirective();

    expect(directive.key()).toBe("test-key");
  });

  it("should expose the host element via el", async () => {
    const { directive } = await renderDirective();

    expect(directive.el.nativeElement).toBeInstanceOf(HTMLDivElement);
  });
});
