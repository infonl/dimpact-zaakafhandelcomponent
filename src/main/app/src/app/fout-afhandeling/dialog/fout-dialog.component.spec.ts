/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import {
  MAT_DIALOG_DATA,
  MatDialog,
  MatDialogRef,
} from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { FoutDialogComponent } from "./fout-dialog.component";

async function setup(data: string) {
  const mockDialogRef: Pick<MatDialogRef<FoutDialogComponent>, "close"> = {
    close: jest.fn(),
  };

  await render(FoutDialogComponent, {
    providers: [
      provideTranslateService(),
      { provide: MatDialogRef, useValue: mockDialogRef },
      { provide: MAT_DIALOG_DATA, useValue: data },
    ],
  });

  return { mockDialogRef, user: userEvent.setup() };
}

describe(FoutDialogComponent.name, () => {
  it("renders the injected data string in the dialog content", async () => {
    await setup("some.error.translation.key");

    expect(screen.getByText("some.error.translation.key")).toBeInTheDocument();
  });

  it("toolbar close button calls dialogRef.close()", async () => {
    const { user, mockDialogRef } = await setup("error.key");

    await user.click(screen.getByText("close"));

    expect(mockDialogRef.close).toHaveBeenCalled();
  });

  it("actions close button calls dialogRef.close()", async () => {
    const { user, mockDialogRef } = await setup("error.key");

    const [, actionsClose] = screen.getAllByRole("button", {
      name: "actie.sluiten",
    });
    await user.click(actionsClose);

    expect(mockDialogRef.close).toHaveBeenCalled();
  });

  it("names the dialog after its title only, so that a screen reader does not read the close button as part of the title", async () => {
    await render("", { providers: [provideTranslateService()] });

    TestBed.inject(MatDialog).open(FoutDialogComponent, { data: "error.key" });

    const title = await screen.findByRole("heading", {
      name: "dialoog.error.titel.algemeen",
    });
    // toHaveAccessibleName cannot prove this: unlike a browser, it leaves the aria-label of a button out of the name
    await waitFor(() =>
      expect(screen.getByRole("dialog")).toHaveAttribute(
        "aria-labelledby",
        title.id,
      ),
    );
  });
});
