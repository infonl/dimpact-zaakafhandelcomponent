/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FileFormatExtensionMapping } from "src/app/informatie-objecten/model/file-format";
import { MimetypeToExtensionPipe } from "./mimetypeToExtension.pipe";

describe("Mimetype to extension pipe", () => {
  it("should create the correct key values for all expected strings", () => {
    const pipe = new MimetypeToExtensionPipe();

    for (const [mimetype, extension] of Object.entries(
      FileFormatExtensionMapping,
    )) {
      expect(pipe.transform(mimetype)).toBe(extension);
    }
  });

  it("should safely parse the provided value if the mimtype does not exist in list", () => {
    const pipe = new MimetypeToExtensionPipe();

    expect(pipe.transform("not a key")).toBe("not a key");
  });
});
