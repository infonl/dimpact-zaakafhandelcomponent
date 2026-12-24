/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Service } from "@angular/core";

@Service()
export class FormioBootstrapLoaderService {
  private styleSheetPromise: Promise<CSSStyleSheet> | null = null;

  getBootstrapStyleSheet(): Promise<CSSStyleSheet> {
    this.styleSheetPromise ??= this.loadStyleSheet();
    return this.styleSheetPromise;
  }

  private async loadStyleSheet(): Promise<CSSStyleSheet> {
    const response = await fetch("/assets/vendor/bootstrap/bootstrap.min.css");
    const css = await response.text();
    const styleSheet = new CSSStyleSheet();
    const hostScopedCss = css
      .replace(/^@charset "[^"]*";/, "")
      .replace(/:root\b/g, ":host");
    // In a layer, the unlayered component styles win from Bootstrap at any specificity.
    await styleSheet.replace(`@layer bootstrap { ${hostScopedCss} }`);
    return styleSheet;
  }
}
