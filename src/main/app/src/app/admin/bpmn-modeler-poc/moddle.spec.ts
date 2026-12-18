/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { BpmnModdle } from "bpmn-moddle";
import flowable from "./flowable.json";
import { modelElementsOf, textOf } from "./moddle";

async function elementIdsOf(xml: string) {
  const { rootElement } = await new BpmnModdle({ flowable }).fromXML(xml);
  return modelElementsOf(rootElement).map((element) =>
    textOf(element.get("id")),
  );
}

describe("modelElementsOf", () => {
  it("should list every element of the process, also in a sub-process and without a shape in the diagram, because the upload checks every element", async () => {
    const ids = await elementIdsOf(`<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" id="Definitions_elements" targetNamespace="http://www.flowable.org/processdef">
  <process id="Proces" isExecutable="true">
    <startEvent id="Start" />
    <dataObject id="Gegevens" />
    <subProcess id="Deelproces">
      <scriptTask id="Bereken" />
    </subProcess>
    <group id="Groep" />
  </process>
</definitions>`);

    expect(ids).toEqual([
      "Proces",
      "Start",
      "Gegevens",
      "Deelproces",
      "Bereken",
      "Groep",
    ]);
  });

  it("should list the process of a participant once, as the participant", async () => {
    const ids = await elementIdsOf(`<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" id="Definitions_pool" targetNamespace="http://www.flowable.org/processdef">
  <collaboration id="Samenwerking">
    <participant id="Gemeente" processRef="Proces" />
  </collaboration>
  <process id="Proces" isExecutable="true">
    <startEvent id="Start" />
  </process>
</definitions>`);

    expect(ids).toEqual(["Samenwerking", "Gemeente", "Start"]);
  });
});
