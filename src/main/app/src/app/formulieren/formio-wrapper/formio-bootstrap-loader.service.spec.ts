/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import { FormioBootstrapLoaderService } from "./formio-bootstrap-loader.service";

describe(FormioBootstrapLoaderService.name, () => {
  const bootstrapCss =
    '@charset "UTF-8";:root,[data-bs-theme=light]{--bs-primary:#0d6efd}.btn{color:red}';

  let replacedCss: string[];

  beforeEach(() => {
    replacedCss = [];
    globalThis.fetch = jest.fn().mockResolvedValue({
      text: () => Promise.resolve(bootstrapCss),
    });
    globalThis.CSSStyleSheet = class {
      replace(css: string) {
        replacedCss.push(css);
        return Promise.resolve(this);
      }
    } as typeof CSSStyleSheet;
  });

  it("puts Bootstrap in a cascade layer, so the unlayered styles of the Form.io wrapper win from it at any specificity", async () => {
    await TestBed.inject(FormioBootstrapLoaderService).getBootstrapStyleSheet();

    expect(replacedCss).toEqual([
      "@layer bootstrap { :host,[data-bs-theme=light]{--bs-primary:#0d6efd}.btn{color:red} }",
    ]);
  });

  it("fetches and builds the style sheet once for every form", async () => {
    const service = TestBed.inject(FormioBootstrapLoaderService);

    const [first, second] = await Promise.all([
      service.getBootstrapStyleSheet(),
      service.getBootstrapStyleSheet(),
    ]);

    expect(first).toBe(second);
    expect(globalThis.fetch).toHaveBeenCalledTimes(1);
  });
});
