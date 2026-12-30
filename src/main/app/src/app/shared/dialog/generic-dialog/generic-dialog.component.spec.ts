/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { GenericDialogComponent } from "./generic-dialog.component";

@Component({
  imports: [GenericDialogComponent],
  template: `<zac-generic-dialog titleKey="actie.zaak.opschorten" />`,
})
class DialogHostComponent {}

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

const closeButton = () => screen.getByRole("button", { name: "actie.sluiten" });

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

  it("names the dialog that it is opened in after its title", async () => {
    await render("", { providers: [provideTranslateService()] });

    TestBed.inject(MatDialog).open(DialogHostComponent);

    const title = await screen.findByRole("heading", {
      name: "actie.zaak.opschorten",
    });
    await waitFor(() =>
      expect(screen.getByRole("dialog")).toHaveAttribute(
        "aria-labelledby",
        title.id,
      ),
    );
    expect(screen.getByRole("dialog")).toHaveAccessibleName(
      "actie.zaak.opschorten",
    );
  });
});
