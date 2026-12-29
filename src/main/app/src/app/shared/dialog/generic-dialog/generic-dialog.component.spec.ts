/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { GenericDialogComponent } from "./generic-dialog.component";

const setup = async ({
  melding,
  loading = false,
}: { melding?: string; loading?: boolean } = {}) => {
  const onCancelled = jest.fn();
  await render(
    `<zac-generic-dialog
      titleKey="actie.zaak.opschorten"
      icon="pause"
      [melding]="melding"
      [loading]="loading"
      (cancelled)="onCancelled()"
    >
      <span>projected body</span>
    </zac-generic-dialog>`,
    {
      imports: [GenericDialogComponent],
      componentProperties: { melding, loading, onCancelled },
      providers: [provideTranslateService()],
    },
  );
  return { onCancelled };
};

const closeButton = () =>
  within(screen.getByRole("heading")).getByRole("button");

describe(GenericDialogComponent.name, () => {
  it("renders the title and the projected content", async () => {
    await setup();

    expect(screen.getByRole("heading")).toHaveTextContent(
      "actie.zaak.opschorten",
    );
    expect(screen.getByText("projected body")).toBeInTheDocument();
  });

  it("renders the melding when provided", async () => {
    await setup({ melding: "een melding" });

    expect(screen.getByText("een melding")).toBeInTheDocument();
  });

  it("emits cancel when the close (X) button is clicked", async () => {
    const user = userEvent.setup();
    const { onCancelled } = await setup();

    await user.click(closeButton());

    expect(onCancelled).toHaveBeenCalledTimes(1);
  });

  it("disables the close (X) button while loading", async () => {
    await setup({ loading: true });

    expect(closeButton()).toBeDisabled();
  });
});
