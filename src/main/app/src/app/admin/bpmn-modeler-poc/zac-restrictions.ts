/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import type ContextPad from "diagram-js/lib/features/context-pad/ContextPad";
import type { ContextPadEntries } from "diagram-js/lib/features/context-pad/ContextPadProvider";
import type Palette from "diagram-js/lib/features/palette/Palette";
import type { PaletteEntries } from "diagram-js/lib/features/palette/PaletteProvider";
import type PopupMenu from "diagram-js/lib/features/popup-menu/PopupMenu";
import type {
  PopupMenuEntries,
  PopupMenuHeaderEntries,
} from "diagram-js/lib/features/popup-menu/PopupMenuProvider";
import {
  ModdleObject,
  delegateFieldOf,
  delegateFieldsOf,
  extensionElementsOf,
  isModdleObject,
  moddleObjectsIn,
  textOf,
} from "./moddle";
import type { DelegateField } from "./panel-form";
import {
  isBranchWithoutCondition,
  isConditionalFlowWithoutCondition,
  isInclusiveBranchWithoutConditionBesideDefault,
} from "./sequence-flow";

// lower than the default 1000, so these providers edit the entries of bpmn-js
const AFTER_DEFAULT_PROVIDERS = 500;

// the parts that BpmnModelValidator of the backend accepts
const ALLOWED_REPLACE_ENTRIES = new Set([
  "replace-with-none-start",
  "replace-with-none-end",
  "replace-with-terminate-end",
  "replace-with-user-task",
  "replace-with-service-task",
  "replace-with-exclusive-gateway",
  "replace-with-inclusive-gateway",
  "replace-with-parallel-gateway",
  "replace-with-sequence-flow",
  "replace-with-default-flow",
  "replace-with-conditional-flow",
]);

// Flowable does not run a standard loop, and the panel cannot give a multi-instance activity its collection
const LOOP_TOGGLE_ENTRIES = [
  "toggle-loop",
  "toggle-parallel-mi",
  "toggle-sequential-mi",
];

const ALLOWED_PALETTE_CREATE_ENTRIES = new Set([
  "create.start-event",
  "create.end-event",
  "create.exclusive-gateway",
  "create.task",
]);

const ALLOWED_CONTEXT_PAD_APPEND_ENTRIES = new Set([
  "append.end-event",
  "append.gateway",
  "append.append-task",
  "append.text-annotation",
]);

const ALLOWED_FLOW_ELEMENT_TYPES = new Set([
  "bpmn:StartEvent",
  "bpmn:EndEvent",
  "bpmn:UserTask",
  "bpmn:ServiceTask",
  "bpmn:ExclusiveGateway",
  "bpmn:InclusiveGateway",
  "bpmn:ParallelGateway",
  "bpmn:SequenceFlow",
]);

function withoutEntries<Entry>(
  entries: Record<string, Entry>,
  isRemoved: (id: string) => boolean,
) {
  return Object.fromEntries(
    Object.entries(entries).filter(([id]) => !isRemoved(id)),
  );
}

export function zacReplaceEntries<Entry>(entries: Record<string, Entry>) {
  return withoutEntries(entries, (id) => !ALLOWED_REPLACE_ENTRIES.has(id));
}

// diagram-js passes the header entries as an object by id, where its types declare an array
export function withoutLoopToggles<Entries extends object>(entries: Entries) {
  for (const id of LOOP_TOGGLE_ENTRIES) Reflect.deleteProperty(entries, id);
  return entries;
}

export function zacPaletteEntries<Entry>(entries: Record<string, Entry>) {
  return withoutEntries(
    entries,
    (id) => id.startsWith("create.") && !ALLOWED_PALETTE_CREATE_ENTRIES.has(id),
  );
}

export function zacContextPadEntries<Entry>(entries: Record<string, Entry>) {
  return withoutEntries(
    entries,
    (id) =>
      id.startsWith("append.") && !ALLOWED_CONTEXT_PAD_APPEND_ENTRIES.has(id),
  );
}

class ZacReplaceMenuProvider {
  static $inject = ["popupMenu"];

  constructor(popupMenu: PopupMenu) {
    popupMenu.registerProvider("bpmn-replace", AFTER_DEFAULT_PROVIDERS, this);
  }

  getPopupMenuEntries() {
    return (entries: PopupMenuEntries): PopupMenuEntries =>
      zacReplaceEntries(entries);
  }

  getPopupMenuHeaderEntries() {
    return (entries: PopupMenuHeaderEntries): PopupMenuHeaderEntries =>
      withoutLoopToggles(entries);
  }
}

class ZacPaletteProvider {
  static $inject = ["palette"];

  constructor(palette: Palette) {
    palette.registerProvider(AFTER_DEFAULT_PROVIDERS, this);
  }

  getPaletteEntries() {
    return (entries: PaletteEntries): PaletteEntries =>
      zacPaletteEntries(entries);
  }
}

class ZacContextPadProvider {
  static $inject = ["contextPad"];

  constructor(contextPad: ContextPad) {
    contextPad.registerProvider(AFTER_DEFAULT_PROVIDERS, this);
  }

  getContextPadEntries() {
    return (entries: ContextPadEntries): ContextPadEntries =>
      zacContextPadEntries(entries);
  }
}

export const zacRestrictionsModule = {
  __init__: [
    "zacReplaceMenuProvider",
    "zacPaletteProvider",
    "zacContextPadProvider",
  ],
  zacReplaceMenuProvider: ["type", ZacReplaceMenuProvider],
  zacPaletteProvider: ["type", ZacPaletteProvider],
  zacContextPadProvider: ["type", ZacContextPadProvider],
};

function typeLabel(type: string) {
  const words = type
    .replace(/^\w+:/, "")
    .replace(/(EventDefinition|Element)$/, "")
    .split(/(?=[A-Z])/);
  const sentence = words.join(" ").toLowerCase();
  return sentence.charAt(0).toUpperCase() + sentence.slice(1);
}

function eventDefinitionsOf(businessObject: ModdleObject) {
  return moddleObjectsIn(businessObject.get("eventDefinitions"));
}

function violationOfServiceTask(serviceTask: ModdleObject) {
  const type = textOf(serviceTask.get("flowable:type"));
  if (type) return `Service task van type '${type}'`;
  if (textOf(serviceTask.get("flowable:class"))) return null;
  if (textOf(serviceTask.get("flowable:delegateExpression"))) {
    return "Service task met delegate expression";
  }
  if (textOf(serviceTask.get("flowable:expression"))) {
    return "Service task met expression";
  }
  return "Service task zonder delegate class";
}

function violationOfFlowElement(flowElement: ModdleObject) {
  switch (flowElement.$type) {
    case "bpmn:StartEvent": {
      const eventDefinition = eventDefinitionsOf(flowElement).at(0);
      return eventDefinition
        ? `${typeLabel(eventDefinition.$type)} start event`
        : null;
    }
    case "bpmn:EndEvent": {
      const eventDefinition = eventDefinitionsOf(flowElement).find(
        ({ $type }) => $type !== "bpmn:TerminateEventDefinition",
      );
      return eventDefinition
        ? `${typeLabel(eventDefinition.$type)} end event`
        : null;
    }
    case "bpmn:ServiceTask":
      return violationOfServiceTask(flowElement);
    case "bpmn:SequenceFlow": {
      const condition = flowElement.get("conditionExpression");
      const language = isModdleObject(condition)
        ? textOf(condition.get("language")).trim()
        : "";
      return language ? `Sequence flow met conditietaal '${language}'` : null;
    }
    case "bpmn:Task":
      return "Task zonder type";
    default:
      return ALLOWED_FLOW_ELEMENT_TYPES.has(flowElement.$type)
        ? null
        : typeLabel(flowElement.$type);
  }
}

function violationOfListener(listener: ModdleObject) {
  const kind = typeLabel(listener.$type);
  if (listener.$type === "flowable:EventListener") return kind;
  if (textOf(listener.get("class")) || textOf(listener.get("expression"))) {
    return null;
  }
  return textOf(listener.get("delegateExpression"))
    ? `${kind} met delegate expression`
    : `${kind} zonder class of expression`;
}

const LISTENER_TYPES = new Set([
  "flowable:ExecutionListener",
  "flowable:TaskListener",
  "flowable:EventListener",
]);

function listenersOf(businessObject: ModdleObject) {
  return (extensionElementsOf(businessObject)?.values ?? []).filter((value) =>
    LISTENER_TYPES.has(value.$type),
  );
}

function listenerViolationsOf(businessObject: ModdleObject) {
  return listenersOf(businessObject).flatMap(
    (listener) => violationOfListener(listener) ?? [],
  );
}

/**
 * Mirrors BpmnModelValidator of the backend, except for the check of the delegate class names: a delegate class
 * counts as allowed here, whichever class it is.
 */
export function zacViolationsOf(businessObject: ModdleObject): string[] {
  if (businessObject.$type === "bpmn:Participant") {
    const process = businessObject.get("processRef");
    return isModdleObject(process) ? listenerViolationsOf(process) : [];
  }
  if (businessObject.$type === "bpmn:Group") return ["Group"];
  const elementViolation = businessObject.$instanceOf("bpmn:FlowElement")
    ? violationOfFlowElement(businessObject)
    : null;
  return [
    ...(elementViolation ? [elementViolation] : []),
    ...listenerViolationsOf(businessObject),
  ];
}

/**
 * Errors in a model that the upload accepts, but that does not run as intended: stricter than BpmnModelValidator.
 */
export function modelErrorsOf(businessObject: ModdleObject): string[] {
  return [
    flowErrorOf(businessObject),
    loopErrorOf(businessObject),
    ...fieldsOf(businessObject).map(fieldErrorOf),
  ].filter((error) => error !== null);
}

function flowErrorOf(businessObject: ModdleObject) {
  if (isBranchWithoutCondition(businessObject)) {
    return "Tak van exclusive gateway zonder conditie";
  }
  if (isInclusiveBranchWithoutConditionBesideDefault(businessObject)) {
    return "Tak van inclusive gateway zonder conditie naast een default flow";
  }
  if (isConditionalFlowWithoutCondition(businessObject)) {
    return "Conditional flow zonder conditie";
  }
  return null;
}

function hasText(value: unknown) {
  return textOf(value).trim() !== "";
}

function loopErrorOf(businessObject: ModdleObject) {
  const loop = businessObject.get("loopCharacteristics");
  if (!isModdleObject(loop)) return null;
  if (loop.$type !== "bpmn:MultiInstanceLoopCharacteristics") {
    return "Loop: niet ondersteund door Flowable";
  }
  const cardinality = loop.get("loopCardinality");
  const hasInput =
    hasText(loop.get("flowable:collection")) ||
    isModdleObject(loop.get("loopDataInputRef")) ||
    (isModdleObject(cardinality) && hasText(cardinality.get("body")));
  return hasInput ? null : "Multi-instance zonder collection of cardinality";
}

function fieldsOf(businessObject: ModdleObject): DelegateField[] {
  return [
    ...delegateFieldsOf(businessObject),
    ...listenersOf(businessObject).flatMap((listener) =>
      moddleObjectsIn(listener.get("fields")).map(delegateFieldOf),
    ),
  ];
}

function fieldErrorOf({ name, value }: DelegateField) {
  if (!name.trim()) return "Veld zonder naam";
  if (!value.trim()) return `Veld '${name}' zonder waarde`;
  return null;
}

export function problemsOf(businessObject: ModdleObject): string[] {
  return [
    ...zacViolationsOf(businessObject).map(
      (violation) => `${violation}: niet ondersteund door ZAC`,
    ),
    ...modelErrorsOf(businessObject),
  ];
}

export interface ElementProblem {
  id: string;
  name: string;
  problem: string;
}

export function sortByProblem<Problem extends ElementProblem>(
  problems: Problem[],
) {
  return [...problems].sort((left, right) =>
    left.problem.localeCompare(right.problem),
  );
}
