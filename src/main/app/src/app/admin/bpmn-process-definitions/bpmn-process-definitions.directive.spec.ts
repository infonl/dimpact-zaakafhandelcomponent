/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, viewChild } from "@angular/core";
import { render } from "@testing-library/angular";
import { BpmnNodeRowDirective } from "./bpmn-process-definitions.directive";

@Component({
  imports: [BpmnNodeRowDirective],
  template: `<div zacBpmnNodeRow="test-key"></div>`,
})
class HostComponent {
  readonly directive = viewChild.required(BpmnNodeRowDirective);
}

const renderDirective = async () => {
  const { fixture } = await render(HostComponent);
  return { directive: fixture.componentInstance.directive() };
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
