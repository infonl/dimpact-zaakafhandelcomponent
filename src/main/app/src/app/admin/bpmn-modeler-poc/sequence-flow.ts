/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ModdleObject, textOf } from "./moddle";

function isModdleObject(value: unknown): value is ModdleObject {
  return typeof value === "object" && value !== null && "$type" in value;
}

function sourceOf(sequenceFlow: ModdleObject) {
  const source = sequenceFlow.get("sourceRef");
  return isModdleObject(source) ? source : null;
}

export function isGatewayBranch(sequenceFlow: ModdleObject) {
  return (
    sequenceFlow.$type === "bpmn:SequenceFlow" &&
    sourceOf(sequenceFlow)?.$type === "bpmn:ExclusiveGateway"
  );
}

export function conditionOf(sequenceFlow: ModdleObject) {
  const condition = sequenceFlow.get("conditionExpression");
  return isModdleObject(condition) ? textOf(condition.get("body")) : "";
}

export function isDefaultFlow(sequenceFlow: ModdleObject) {
  const source = sourceOf(sequenceFlow);
  return source !== null && source.get("default") === sequenceFlow;
}
