/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ModdleObject, isModdleObject, textOf } from "./moddle";

function sourceOf(sequenceFlow: ModdleObject) {
  const source = sequenceFlow.get("sourceRef");
  return isModdleObject(source) ? source : null;
}

const GATEWAYS_WITH_CONDITIONAL_BRANCHES = [
  "bpmn:ExclusiveGateway",
  "bpmn:InclusiveGateway",
];

function isBranchOf(sequenceFlow: ModdleObject, gatewayTypes: string[]) {
  const sourceType = sourceOf(sequenceFlow)?.$type;
  return (
    sequenceFlow.$type === "bpmn:SequenceFlow" &&
    sourceType !== undefined &&
    gatewayTypes.includes(sourceType)
  );
}

function isGatewayBranch(sequenceFlow: ModdleObject) {
  return isBranchOf(sequenceFlow, GATEWAYS_WITH_CONDITIONAL_BRANCHES);
}

function isExclusiveGatewayBranch(sequenceFlow: ModdleObject) {
  return isBranchOf(sequenceFlow, ["bpmn:ExclusiveGateway"]);
}

function isInclusiveGatewayBranch(sequenceFlow: ModdleObject) {
  return isBranchOf(sequenceFlow, ["bpmn:InclusiveGateway"]);
}

function isActivityFlow(sequenceFlow: ModdleObject) {
  return (
    sequenceFlow.$type === "bpmn:SequenceFlow" &&
    sourceOf(sequenceFlow)?.$instanceOf("bpmn:Activity") === true
  );
}

export function hasSequenceFlowPanel(sequenceFlow: ModdleObject) {
  return isGatewayBranch(sequenceFlow) || isActivityFlow(sequenceFlow);
}

export function conditionOf(sequenceFlow: ModdleObject) {
  const condition = sequenceFlow.get("conditionExpression");
  return isModdleObject(condition) ? textOf(condition.get("body")) : "";
}

function branchesOfSource(sequenceFlow: ModdleObject) {
  const source = sourceOf(sequenceFlow);
  const flowElements = sequenceFlow.$parent?.get("flowElements");
  if (!source || !Array.isArray(flowElements)) return [];
  return flowElements.filter(
    (element) =>
      isModdleObject(element) &&
      element.$type === "bpmn:SequenceFlow" &&
      element.get("sourceRef") === source,
  );
}

// Flowable takes a branch without a condition as true, so it wins over the branches after it
export function isBranchWithoutCondition(sequenceFlow: ModdleObject) {
  return (
    isExclusiveGatewayBranch(sequenceFlow) &&
    !isDefaultFlow(sequenceFlow) &&
    !conditionOf(sequenceFlow).trim() &&
    branchesOfSource(sequenceFlow).length > 1
  );
}

// Flowable takes the default flow of an inclusive gateway only when it takes no other branch
export function isInclusiveBranchWithoutConditionBesideDefault(
  sequenceFlow: ModdleObject,
) {
  return (
    isInclusiveGatewayBranch(sequenceFlow) &&
    !isDefaultFlow(sequenceFlow) &&
    !conditionOf(sequenceFlow).trim() &&
    isModdleObject(sourceOf(sequenceFlow)?.get("default"))
  );
}

export function isConditionalFlowWithoutCondition(sequenceFlow: ModdleObject) {
  return (
    isActivityFlow(sequenceFlow) &&
    isModdleObject(sequenceFlow.get("conditionExpression")) &&
    !conditionOf(sequenceFlow).trim()
  );
}

function labelOf(element: unknown) {
  if (!isModdleObject(element)) return "";
  return textOf(element.get("name")) || textOf(element.get("id"));
}

export function routeOf(sequenceFlow: ModdleObject) {
  return `${labelOf(sequenceFlow.get("sourceRef"))} → ${labelOf(sequenceFlow.get("targetRef"))}`;
}

export function isDefaultFlow(sequenceFlow: ModdleObject) {
  const source = sourceOf(sequenceFlow);
  return source !== null && source.get("default") === sequenceFlow;
}
