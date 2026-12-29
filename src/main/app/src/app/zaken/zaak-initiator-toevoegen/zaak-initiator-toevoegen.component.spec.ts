/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZaakInitiatorToevoegenComponent } from "./zaak-initiator-toevoegen.component";

describe(ZaakInitiatorToevoegenComponent.name, () => {
  const user = userEvent.setup();

  const setup = async (toevoegenToegestaan: boolean) => {
    const add = jest.fn();
    const { rerender } = await render(ZaakInitiatorToevoegenComponent, {
      inputs: { toevoegenToegestaan },
      on: { add },
      providers: [provideTranslateService()],
    });
    return { add, rerender };
  };

  const addButton = () =>
    screen.queryByRole("button", { name: "actie.initiator.koppelen" });

  it("tells that the zaak has no initiator", async () => {
    await setup(false);

    expect(screen.getByText("msg.zaak.geen.initiator")).toBeInTheDocument();
  });

  it("hides the add button when adding an initiator is not allowed", async () => {
    await setup(false);

    expect(addButton()).not.toBeInTheDocument();
  });

  it("shows the add button when adding an initiator is allowed", async () => {
    await setup(true);

    expect(addButton()).toBeInTheDocument();
  });

  it("shows the add button once adding an initiator becomes allowed", async () => {
    const { rerender } = await setup(false);

    await rerender({
      inputs: { toevoegenToegestaan: true },
      partialUpdate: true,
    });

    expect(addButton()).toBeInTheDocument();
  });

  it("hides the add button once adding an initiator is no longer allowed", async () => {
    const { rerender } = await setup(true);

    await rerender({
      inputs: { toevoegenToegestaan: false },
      partialUpdate: true,
    });

    expect(addButton()).not.toBeInTheDocument();
  });

  it("emits add when the add button is clicked", async () => {
    const { add } = await setup(true);

    await user.click(
      screen.getByRole("button", { name: "actie.initiator.koppelen" }),
    );

    expect(add).toHaveBeenCalledTimes(1);
  });
});
