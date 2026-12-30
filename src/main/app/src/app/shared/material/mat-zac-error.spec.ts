/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { render, screen } from "@testing-library/angular";
import { EnhanceMatErrorDirective } from "./mat-zac-error";

describe(EnhanceMatErrorDirective.name, () => {
  const renderError = () =>
    render(`<span zacEnhanceMatError>Some error message</span>`, {
      imports: [EnhanceMatErrorDirective],
    });

  it("sets title to innerHTML of the host element after view init", async () => {
    await renderError();

    expect(screen.getByText("Some error message")).toHaveAttribute(
      "title",
      "Some error message",
    );
  });

  it("sets ellipsis CSS on the host element after view init", async () => {
    await renderError();

    expect(screen.getByText("Some error message")).toHaveStyle({
      textOverflow: "ellipsis",
      overflow: "hidden",
      whiteSpace: "nowrap",
    });
  });
});
