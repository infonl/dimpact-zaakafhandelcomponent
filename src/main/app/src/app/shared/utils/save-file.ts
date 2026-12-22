/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

type SaveFilePickerOptions = {
  id?: string;
  suggestedName?: string;
  types?: {
    description?: string;
    accept: Record<string, string[]>;
  }[];
};

declare global {
  // eslint-disable-next-line @typescript-eslint/consistent-type-definitions -- only an interface can extend the Window of `lib.dom`
  interface Window {
    // the File System Access API is not part of `lib.dom`, as only Chromium browsers implement it
    showSaveFilePicker?: (
      options?: SaveFilePickerOptions,
    ) => Promise<FileSystemFileHandle>;
  }
}

export function promptForSaveLocation(
  options: SaveFilePickerOptions,
): Promise<FileSystemFileHandle | null> {
  return window.showSaveFilePicker?.(options) ?? Promise.resolve(null);
}

export async function writeFile(
  fileHandle: FileSystemFileHandle,
  content: Blob,
) {
  const writableStream = await fileHandle.createWritable();
  await writableStream.write(content);
  await writableStream.close();
}
