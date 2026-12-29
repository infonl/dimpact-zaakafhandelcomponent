/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { render, screen } from "@testing-library/angular";
import { ZacNarrowMatCheckboxDirective } from "./narrow-checkbox.directive";

describe(ZacNarrowMatCheckboxDirective.name, () => {
  it("should add mat-narrow-checkbox class to the host element", async () => {
    await render("<div zacNarrowMatCheckbox>checkbox</div>", {
      imports: [ZacNarrowMatCheckboxDirective],
    });

    expect(screen.getByText("checkbox")).toHaveClass("mat-narrow-checkbox");
  });
});
