/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { sleep } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";
import { OutsideClickDirective } from "./outside-click.directive";

describe(OutsideClickDirective.name, () => {
  async function renderListening({ hasEditOverlay = false } = {}) {
    const onOutsideClick = jest.fn();
    await render(
      `<div zacOutsideClick (zacOutsideClick)="onOutsideClick($event)">
        <span>inside</span>
      </div>`,
      {
        imports: [OutsideClickDirective],
        componentProperties: { onOutsideClick },
        providers: [
          {
            provide: UtilService,
            useValue: {
              hasEditOverlay: () => hasEditOverlay,
            } satisfies Pick<UtilService, "hasEditOverlay">,
          },
        ],
      },
    );
    await sleep();
    return { onOutsideClick, user: userEvent.setup() };
  }

  it("should emit outsideClick when clicking outside the host element", async () => {
    const { onOutsideClick, user } = await renderListening();

    await user.click(document.body);

    expect(onOutsideClick).toHaveBeenCalledTimes(1);
  });

  it("should not emit when clicking inside the host element", async () => {
    const { onOutsideClick, user } = await renderListening();

    await user.click(screen.getByText("inside"));

    expect(onOutsideClick).not.toHaveBeenCalled();
  });

  it("should not emit when hasEditOverlay returns true", async () => {
    const { onOutsideClick, user } = await renderListening({
      hasEditOverlay: true,
    });

    await user.click(document.body);

    expect(onOutsideClick).not.toHaveBeenCalled();
  });
});
