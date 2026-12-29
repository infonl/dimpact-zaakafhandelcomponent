/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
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
});
