/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import type Palette from "diagram-js/lib/features/palette/Palette";
import type { PaletteEntries } from "diagram-js/lib/features/palette/PaletteProvider";
import type PopupMenu from "diagram-js/lib/features/popup-menu/PopupMenu";
import type { PopupMenuEntries } from "diagram-js/lib/features/popup-menu/PopupMenuProvider";
import type { ModdleObject } from "./moddle";

// lower than the default 1000, so these providers edit the entries of bpmn-js
const AFTER_DEFAULT_PROVIDERS = 500;

// Flowable 8 has no parser for link events and cannot execute a complex gateway
const UNSUPPORTED_REPLACE_ENTRIES = new Set([
  "replace-with-complex-gateway",
  "replace-with-link-intermediate-catch",
  "replace-with-link-intermediate-throw",
]);

// a script task runs code on the ZAC server
const REMOVED_REPLACE_ENTRIES = new Set(["replace-with-script-task"]);

// Flowable 8 drops a group; the palette has no disabled state
const REMOVED_PALETTE_ENTRIES = new Set(["create.group"]);

const UNSUPPORTED_DESCRIPTION = "Niet ondersteund door Flowable";

class FlowableReplaceMenuProvider {
  static $inject = ["popupMenu"];

  constructor(popupMenu: PopupMenu) {
    popupMenu.registerProvider("bpmn-replace", AFTER_DEFAULT_PROVIDERS, this);
  }

  getPopupMenuEntries() {
    return (entries: PopupMenuEntries): PopupMenuEntries =>
      Object.fromEntries(
        Object.entries(entries)
          .filter(([id]) => !REMOVED_REPLACE_ENTRIES.has(id))
          .map(([id, entry]) => [
            id,
            UNSUPPORTED_REPLACE_ENTRIES.has(id)
              ? {
                  ...entry,
                  disabled: true,
                  title: UNSUPPORTED_DESCRIPTION,
                  description: UNSUPPORTED_DESCRIPTION,
                }
              : entry,
          ]),
      );
  }
}

class FlowablePaletteProvider {
  static $inject = ["palette"];

  constructor(palette: Palette) {
    palette.registerProvider(AFTER_DEFAULT_PROVIDERS, this);
  }

  getPaletteEntries() {
    return (entries: PaletteEntries): PaletteEntries =>
      Object.fromEntries(
        Object.entries(entries).filter(
          ([id]) => !REMOVED_PALETTE_ENTRIES.has(id),
        ),
      );
  }
}

export const flowableRestrictionsModule = {
  __init__: ["flowableReplaceMenuProvider", "flowablePaletteProvider"],
  flowableReplaceMenuProvider: ["type", FlowableReplaceMenuProvider],
  flowablePaletteProvider: ["type", FlowablePaletteProvider],
};

const UNSUPPORTED_ELEMENT_KINDS = new Map([
  ["bpmn:ScriptTask", "Script task"],
  ["bpmn:ComplexGateway", "Complex gateway"],
  ["bpmn:Group", "Group"],
]);

function isLinkEventDefinition(value: unknown) {
  return (
    typeof value === "object" &&
    value !== null &&
    "$type" in value &&
    value.$type === "bpmn:LinkEventDefinition"
  );
}

export function unsupportedElementKind(businessObject: ModdleObject) {
  const kind = UNSUPPORTED_ELEMENT_KINDS.get(businessObject.$type);
  if (kind) return kind;
  // ZAC only runs a service task with a delegate class from its allowlist
  if (
    businessObject.$type === "bpmn:ServiceTask" &&
    businessObject.get("flowable:delegateExpression")
  ) {
    return "Service task met delegate expression";
  }
  const eventDefinitions = businessObject.get("eventDefinitions");
  if (
    Array.isArray(eventDefinitions) &&
    eventDefinitions.some(isLinkEventDefinition)
  ) {
    return "Link event";
  }
  return null;
}
