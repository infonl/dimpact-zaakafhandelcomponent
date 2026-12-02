/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FileFormat } from "src/app/informatie-objecten/model/file-format";
import { MimetypeToExtensionPipe } from "./mimetypeToExtension.pipe";

describe("Mimetype to extension pipe", () => {
  it.each(Object.entries(FileFormat))(
    "should map the %s file format to an extension",
    (_fileFormat, mimetype) => {
      const pipe = new MimetypeToExtensionPipe();

      expect(pipe.transform(mimetype)).toMatch(/^\./);
    },
  );

  it("should safely parse the provided value if the mimtype does not exist in list", () => {
    const pipe = new MimetypeToExtensionPipe();

    expect(pipe.transform("not a key")).toBe("not a key");
  });
});
