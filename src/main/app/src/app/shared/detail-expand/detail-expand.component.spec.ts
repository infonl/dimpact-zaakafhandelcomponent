/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { render, screen } from "@testing-library/angular";
import { DetailExpandComponent } from "./detail-expand.component";

describe(DetailExpandComponent.name, () => {
  it("is only expanded while its row is", async () => {
    const { rerender } = await render(
      `<zac-detail-expand role="region" [expanded]="expanded">Details</zac-detail-expand>`,
      {
        imports: [DetailExpandComponent],
        componentProperties: { expanded: false },
      },
    );
    const detail = screen.getByRole("region");

    expect(detail).toHaveTextContent("Details");
    expect(detail).not.toHaveClass("expanded");

    await rerender({ componentProperties: { expanded: true } });

    expect(detail).toHaveClass("expanded");
  });

  it("keeps its content away from the keyboard and screen readers until it is expanded", async () => {
    const { rerender } = await render(
      `<zac-detail-expand role="region" [expanded]="expanded">Details</zac-detail-expand>`,
      {
        imports: [DetailExpandComponent],
        componentProperties: { expanded: false },
      },
    );
    const detail = screen.getByRole("region");

    expect(detail).toHaveAttribute("inert");

    await rerender({ componentProperties: { expanded: true } });

    expect(detail).not.toHaveAttribute("inert");
  });
});
