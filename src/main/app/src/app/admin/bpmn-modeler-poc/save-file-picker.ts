/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

// lets the browser remember the last chosen folder for this editor
const SAVE_FILE_PICKER_ID = "zac-bpmn-modeler";

// showSaveFilePicker is Chromium only and not part of the TypeScript DOM library
interface SaveFilePickerWindow {
  showSaveFilePicker(options: {
    id?: string;
    suggestedName?: string;
    types?: { description: string; accept: Record<string, string[]> }[];
  }): Promise<FileSystemFileHandle>;
}

export function hasSaveFilePicker(
  target: Window,
): target is Window & SaveFilePickerWindow {
  return "showSaveFilePicker" in target;
}

// null when the user cancels the dialog
export async function saveWithFilePicker(
  target: Window & SaveFilePickerWindow,
  blob: Blob,
  suggestedName: string,
) {
  try {
    const fileHandle = await target.showSaveFilePicker({
      id: SAVE_FILE_PICKER_ID,
      suggestedName,
      types: [
        {
          description: "BPMN-bestand",
          accept: { "application/xml": [".bpmn"] },
        },
      ],
    });
    const writable = await fileHandle.createWritable();
    await writable.write(blob);
    await writable.close();
    return fileHandle.name;
  } catch (error) {
    if (error instanceof DOMException && error.name === "AbortError") {
      return null;
    }
    throw error;
  }
}
