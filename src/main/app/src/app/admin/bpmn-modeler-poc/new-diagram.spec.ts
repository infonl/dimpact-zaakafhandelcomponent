/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { newDiagramXml } from "./new-diagram";

function processesOf(xml: string) {
  return Array.from(
    new DOMParser()
      .parseFromString(xml, "application/xml")
      .getElementsByTagName("bpmn:process"),
  );
}

describe("newDiagramXml", () => {
  it("should start an executable process, because Flowable does not deploy a process that is not executable", () => {
    const [process] = processesOf(newDiagramXml());

    expect(process.getAttribute("isExecutable")).toBe("true");
  });

  it("should give every new model its own process id, because the process id is the process definition key", () => {
    const [firstProcess] = processesOf(newDiagramXml());
    const [secondProcess] = processesOf(newDiagramXml());

    expect(firstProcess.getAttribute("id")).not.toBe(
      secondProcess.getAttribute("id"),
    );
  });
});
