/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ContactgegevensComponent } from "./contactgegevens.component";

describe("ContactgegevensComponent", () => {
  const user = userEvent.setup();

  async function setup({ toevoegenToegestaan = false } = {}) {
    const onAdd = jest.fn();
    await render(ContactgegevensComponent, {
      inputs: {
        contactDetails: {
          telephoneNumber: "0612345678",
          emailAddress: "test@example.com",
        },
        toevoegenToegestaan,
      },
      on: { add: onAdd },
      imports: [NoopAnimationsModule],
      providers: [provideTranslateService()],
    });

    return { onAdd };
  }

  function queryKoppelenButton() {
    return screen.queryByRole("button", { name: "actie.initiator.koppelen" });
  }

  it("should render phone number and email address", async () => {
    await setup();

    expect(screen.getByText("0612345678")).toBeInTheDocument();
    expect(screen.getByText("test@example.com")).toBeInTheDocument();
  });

  it("emits add when the user links an initiator", async () => {
    const { onAdd } = await setup({ toevoegenToegestaan: true });

    await user.click(
      screen.getByRole("button", { name: "actie.initiator.koppelen" }),
    );

    expect(onAdd).toHaveBeenCalled();
  });

  it("does not offer to link an initiator when that is not allowed", async () => {
    await setup({ toevoegenToegestaan: false });

    expect(queryKoppelenButton()).not.toBeInTheDocument();
  });
});
