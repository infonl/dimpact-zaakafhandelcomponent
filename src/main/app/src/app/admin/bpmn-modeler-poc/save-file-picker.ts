/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { promptForSaveLocation, writeFile } from "../../shared/utils/save-file";

// lets the browser remember the last chosen folder for this editor
const SAVE_FILE_PICKER_ID = "zac-bpmn-modeler";

export function hasSaveFilePicker() {
  return window.showSaveFilePicker !== undefined;
}

export async function saveWithFilePicker(
  blob: Blob,
  suggestedName: string,
): Promise<string | null> {
  try {
    const fileHandle = await promptForSaveLocation({
      id: SAVE_FILE_PICKER_ID,
      suggestedName,
      types: [
        {
          description: "BPMN-bestand",
          accept: { "application/xml": [".bpmn"] },
        },
      ],
    });
    if (!fileHandle) return null;
    await writeFile(fileHandle, blob);
    return fileHandle.name;
  } catch (error) {
    if (error instanceof DOMException && error.name === "AbortError") {
      return null;
    }
    throw error;
  }
}
