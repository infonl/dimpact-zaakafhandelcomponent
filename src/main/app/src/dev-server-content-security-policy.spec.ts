/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { readFileSync } from "node:fs";
import { join } from "node:path";

describe("the Content-Security-Policy of the development server", () => {
  it("should be the default Content-Security-Policy of WildFly, so a page on port 4200 breaks on it as it does on TEST", () => {
    const configureWildflyCli = readFileSync(
      join(
        __dirname,
        "..",
        "..",
        "resources",
        "wildfly",
        "configure-wildfly.cli",
      ),
      "utf-8",
    );
    const angularJson = JSON.parse(
      readFileSync(join(__dirname, "..", "angular.json"), "utf-8"),
    );

    const wildflyContentSecurityPolicy = configureWildflyCli.match(
      /\$\{env\.CONTENT_SECURITY_POLICY:([^}]+)\}/,
    )?.[1];
    expect(wildflyContentSecurityPolicy).toBeDefined();
    expect(
      angularJson.projects.app.architect.serve.options.headers[
        "Content-Security-Policy"
      ],
    ).toBe(wildflyContentSecurityPolicy);
  });
});
